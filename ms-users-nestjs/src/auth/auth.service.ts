import {
  HttpException,
  HttpStatus,
  Injectable,
  Logger,
  ServiceUnavailableException,
  OnModuleInit,
  UnauthorizedException,
} from '@nestjs/common';

import { ConfigService } from '@nestjs/config';
import { JwtService } from '@nestjs/jwt';
import * as argon2 from 'argon2';
import { createHash, createHmac, randomBytes, randomInt, timingSafeEqual } from 'node:crypto';
import { InjectRepository } from '@nestjs/typeorm';
import { OAuth2Client } from 'google-auth-library';
import { LessThanOrEqual, MoreThan, Repository } from 'typeorm';
import { User } from '../users/entities/user.entity.js';
import { AuthChallenge } from './auth-challenge.entity.js';
import { GmailSender } from './gmail-sender.service.js';
import { EmailCodeDto, GoogleCompleteDto, GoogleRegisterDto } from './verification.dto.js';
import { UsersService } from '../users/users.service.js';
import { LoginDto } from './dto/login.dto/login.dto.js';
import { JwtPayload } from './interfaces/jwt-payload/jwt-payload.interface.js';

/*
 * Política de bloqueo por OTP fallidos:
 * 3 códigos incorrectos consecutivos bloquean la cuenta 30 minutos.
 */
const OTP_MAX_ATTEMPTS = 3;
const OTP_LOCK_MS = 30 * 60 * 1000;

@Injectable()
export class AuthService implements OnModuleInit {
  private readonly logger = new Logger(AuthService.name);

  private dummyHash = '';

  constructor(
    private readonly usersService: UsersService,

    private readonly jwtService: JwtService,

    private readonly configService: ConfigService,
    private readonly gmail: GmailSender,
    @InjectRepository(AuthChallenge) private readonly challenges: Repository<AuthChallenge>,
    @InjectRepository(User) private readonly users: Repository<User>,
  ) {}

  async onModuleInit(): Promise<void> {
    /*
     * Hash ficticio para reducir
     * diferencias temporales entre:
     *
     * usuario inexistente
     * contraseña incorrecta.
     */
    this.dummyHash = await argon2.hash(randomBytes(32).toString('hex'), {
      type: argon2.argon2id,
    });
  }

  async login(dto: LoginDto) {
    const user = await this.usersService.findForAuthentication(dto.identifier);

    /*
     * Aunque no exista el usuario,
     * ejecutamos argon2.verify()
     * contra un hash ficticio.
     */
    const hash = user?.passwordHash ?? this.dummyHash;

    const validPassword = await argon2.verify(hash, dto.password);

    if (!user || !validPassword) {
      throw new UnauthorizedException('Credenciales inválidas');
    }

    return this.afterPrimary(user, true);
  }

  private async afterPrimary(user: User, allowDemo = false) {
    const current = await this.usersService.findActiveWithRoles(user.id);
    if (!current || current.tokenVersion !== user.tokenVersion) {
      throw new UnauthorizedException('La sesión ha expirado');
    }
    if (this.configService.get('EMAIL_MFA_ENABLED') !== 'true') return this.issueSession(current);

    /*
     * Si la cuenta está bloqueada por OTP fallidos,
     * no se genera ni se envía un código nuevo.
     */
    await this.assertOtpNotLocked(current.id);

    const demoCode = allowDemo ? this.demoAccessCode(current) : undefined;
    const code = demoCode ?? String(randomInt(1000000)).padStart(6, '0');
    const salt = randomBytes(16).toString('hex');
    const challenge = await this.createChallenge('email-code', {
      userId: current.id, tokenVersion: current.tokenVersion, email: current.email, method: demoCode ? 'demo' : 'email', salt, digest: this.codeDigest(code, salt),
    }, 300000);
    try {
      if (!demoCode) await this.gmail.sendCode(current.email, code);
    } catch (error) {
      await this.challenges.delete(challenge.id);
      throw error;
    }
    return { requiresEmailCode: true as const, challengeId: challenge.id, method: demoCode ? 'demo' : 'email' };
  }

  async verifyEmail({ challengeId, code }: EmailCodeDto) {
    const result = await this.challenges.manager.transaction(async manager => {
      const repository = manager.getRepository(AuthChallenge);
      const users = manager.getRepository(User);
      const pending = await repository.findOne({
        where: { id: challengeId, kind: 'email-code', expiresAt: MoreThan(new Date()), attempts: MoreThan(0) },
        lock: { mode: 'pessimistic_write' },
      });
      if (!pending || pending.expiresAt.getTime() <= Date.now()) return { status: 'invalid' as const };

      const userId = String(pending.payload.userId);
      const user = await users.findOne({ where: { id: userId }, lock: { mode: 'pessimistic_write' } });
      if (!user) {
        await repository.delete(pending.id);
        return { status: 'invalid' as const };
      }

      /*
       * El bloqueo se evalúa antes de comparar el código:
       * aunque el atacante conserve un challenge válido,
       * no puede seguir probando durante los 30 minutos.
       */
      if (user.otpLockedUntil && user.otpLockedUntil.getTime() > Date.now()) {
        await repository.delete(pending.id);
        return {
          status: 'locked' as const,
          retryAfterSeconds: Math.ceil((user.otpLockedUntil.getTime() - Date.now()) / 1000),
        };
      }

      /*
       * Bloqueo vencido: se limpia de forma perezosa
       * antes de permitir un nuevo intento.
       */
      if (user.otpLockedUntil) {
        await users.update(user.id, { otpLockedUntil: null, failedOtpAttempts: 0 });
      }

      const actual = Buffer.from(this.codeDigest(code, String(pending.payload.salt)), 'hex');
      const expected = Buffer.from(String(pending.payload.digest), 'hex');
      if (!timingSafeEqual(actual, expected)) {
        const failedAttempts = (user.failedOtpAttempts ?? 0) + 1;
        if (failedAttempts >= OTP_MAX_ATTEMPTS) {
          const lockedUntil = new Date(Date.now() + OTP_LOCK_MS);
          await users.update(user.id, { failedOtpAttempts: 0, otpLockedUntil: lockedUntil });
          await repository.delete(pending.id);
          this.logger.warn(`Cuenta ${user.id} bloqueada por OTP fallidos hasta ${lockedUntil.toISOString()}`);
          return { status: 'locked' as const, retryAfterSeconds: OTP_LOCK_MS / 1000 };
        }
        await users.update(user.id, { failedOtpAttempts: failedAttempts });
        await repository.decrement({ id: pending.id }, 'attempts', 1);
        return { status: 'invalid' as const };
      }

      /*
       * Código correcto: se reinicia el contador
       * y se elimina cualquier bloqueo pendiente.
       */
      await users.update(user.id, { failedOtpAttempts: 0, otpLockedUntil: null });
      await repository.delete(pending.id);
      return { status: 'ok' as const, challenge: pending };
    });

    if (result.status === 'locked') throw this.otpLockedException(result.retryAfterSeconds);
    if (result.status === 'invalid') throw new UnauthorizedException('Código incorrecto o expirado');

    const challenge = result.challenge;
    const user = await this.usersService.findActiveWithRoles(String(challenge.payload.userId));
    if (!user || user.tokenVersion !== challenge.payload.tokenVersion || user.email !== challenge.payload.email) {
      throw new UnauthorizedException('La verificación ya no es válida');
    }
    if (challenge.payload.method === 'demo' && this.demoAccessCode(user) !== code) {
      throw new UnauthorizedException('La verificación ya no es válida');
    }
    return this.issueSession(user);
  }

  private async assertOtpNotLocked(userId: string): Promise<void> {
    const user = await this.users.findOne({ where: { id: userId } });
    if (!user) throw new UnauthorizedException('Usuario no autorizado');

    if (user.otpLockedUntil && user.otpLockedUntil.getTime() > Date.now()) {
      throw this.otpLockedException(Math.ceil((user.otpLockedUntil.getTime() - Date.now()) / 1000));
    }

    /*
     * Si el bloqueo ya venció, se limpia para que
     * el usuario recupere sus 3 intentos.
     */
    if (user.otpLockedUntil) {
      await this.users.update(user.id, { otpLockedUntil: null, failedOtpAttempts: 0 });
    }
  }

  private otpLockedException(retryAfterSeconds: number): HttpException {
    const minutes = Math.max(1, Math.ceil(retryAfterSeconds / 60));
    return new HttpException(
      {
        statusCode: HttpStatus.LOCKED,
        message: `Cuenta bloqueada temporalmente por demasiados intentos fallidos. Intenta de nuevo en ${minutes} minuto(s).`,
        retryAfterSeconds,
      },
      HttpStatus.LOCKED,
    );
  }

  private demoAccessCode(user: User): string | undefined {
    if (this.configService.get('NODE_ENV') !== 'development' || !user.demoSeedAccount ||
        !user.email.toLowerCase().endsWith('@example.com')) return undefined;
    return this.configService.get<string>('DEMO_ACCESS_CODE');
  }

  async startGoogle() {
    const client = this.googleClient();
    const verifier = randomBytes(32).toString('base64url');
    const nonce = randomBytes(32).toString('base64url');
    const state = await this.createChallenge('google-state', { verifier, nonce }, 600000);
    const url = new URL(client.generateAuthUrl({
      scope: ['openid', 'email', 'profile'],
      state: state.id,
      code_challenge: createHash('sha256').update(verifier).digest('base64url'),
    }));
    url.searchParams.set('code_challenge_method', 'S256');
    url.searchParams.set('nonce', nonce);
    return { state: state.id, url: url.toString() };
  }

  async finishGoogle(state: string, code: string) {
    const flow = await this.getChallenge(state, 'google-state');
    await this.consume(flow);
    try {
      const client = this.googleClient();
      const { tokens } = await client.getToken({ code, codeVerifier: String(flow.payload.verifier) });
      if (!tokens.id_token) throw new Error();
      const verified = await client.verifyIdToken({
        idToken: tokens.id_token,
        audience: this.configService.get<string>('GOOGLE_CLIENT_ID'),
      });
      const payload = verified.getPayload();
      if (!payload?.sub || !payload.email || !payload.email_verified ||
          (payload as { nonce?: string }).nonce !== flow.payload.nonce) throw new Error();
      const result = await this.createChallenge('google-login', { sub: payload.sub, email: payload.email.toLowerCase() }, 600000);
      return result.id;
    } catch {
      throw new UnauthorizedException('No se pudo verificar la identidad con Google');
    }
  }

  async completeGoogle({ ticket }: GoogleCompleteDto) {
    const proof = await this.getChallenge(ticket, 'google-login');
    const sub = String(proof.payload.sub);
    const email = String(proof.payload.email);
    const linked = await this.users.findOne({ where: { googleSub: sub }, withDeleted: true });
    if (linked?.estado && !linked.fechaEliminacion) {
      await this.consume(proof);
      return this.afterPrimary(linked);
    }
    if (linked || await this.users.exists({ where: { email }, withDeleted: true })) {
      await this.consume(proof);
      throw new UnauthorizedException('Ese correo ya está registrado. Usa el método de acceso de tu cuenta existente.');
    }

    return { requiresGoogleRegistration: true as const, email };
  }

  async registerGoogle({ ticket, ...profile }: GoogleRegisterDto) {
    const proof = await this.getChallenge(ticket, 'google-login');
    const user = await this.usersService.registerWithGoogle(
      { ...profile, email: String(proof.payload.email) },
      String(proof.payload.sub),
      proof.id,
    );
    return this.afterPrimary(user);
  }

  private googleClient() {
    const clientId = this.configService.get<string>('GOOGLE_CLIENT_ID');
    const clientSecret = this.configService.get<string>('GOOGLE_CLIENT_SECRET');
    if (!clientId || !clientSecret) throw new ServiceUnavailableException('Google no está configurado');
    return new OAuth2Client({
      clientId, clientSecret, redirectUri: this.configService.getOrThrow<string>('GOOGLE_REDIRECT_URI'),
    });
  }

  private codeDigest(code: string, salt: string) {
    return createHmac('sha256', this.configService.getOrThrow<string>('JWT_SECRET'))
      .update(`email-code:${salt}:${code}`).digest('hex');
  }

  private async createChallenge(kind: AuthChallenge['kind'], payload: AuthChallenge['payload'], lifetime: number) {
    await this.challenges.delete({ expiresAt: LessThanOrEqual(new Date()) });
    return this.challenges.save(this.challenges.create({
      kind,
      payload,
      expiresAt: new Date(Date.now() + lifetime),
      attempts: kind === 'email-code' ? OTP_MAX_ATTEMPTS : 5,
    }));
  }

  private async getChallenge(id: string, kind: AuthChallenge['kind']) {
    const challenge = await this.challenges.findOneBy({ id, kind, expiresAt: MoreThan(new Date()), attempts: MoreThan(0) });
    if (!challenge) throw new UnauthorizedException('La verificación expiró o se agotaron los intentos');
    return challenge;
  }

  private async consume(challenge: AuthChallenge) {
    const result = await this.challenges.delete({ id: challenge.id, expiresAt: MoreThan(new Date()), attempts: MoreThan(0) });
    if (!result.affected) throw new UnauthorizedException('La verificación ya no es válida');
  }

  private async issueSession(user: User) {
    const payload: JwtPayload = {
      sub: user.id, username: user.username, tokenVersion: user.tokenVersion, typ: 'access',
    };
    const accessToken = await this.jwtService.signAsync(payload);
    const roles = user.userRoles?.filter(role => role.estado && role.role?.estado).map(role => role.role.rol) ?? [];
    return {
      accessToken,
      tokenType: 'Bearer',
      expiresIn: this.configService.get<number>('JWT_EXPIRES_IN_SECONDS') ?? 900,
      user: { id: user.id, username: user.username, email: user.email, roles: [...new Set(roles)] },
    };
  }

  async logout(userId: string): Promise<void> {
    await this.usersService.incrementTokenVersion(userId);
  }
}
