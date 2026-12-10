import { Injectable, Logger, ServiceUnavailableException } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { OAuth2Client } from 'google-auth-library';
import nodemailer from 'nodemailer';
import type { Transporter } from 'nodemailer';
import { randomBytes } from 'node:crypto';

function encodeBody(content: string): string {
  return Buffer.from(content, 'utf8').toString('base64').match(/.{1,76}/g)!.join('\r\n');
}

function securityEmail(sender: string, recipient: string, value: string, reset = false, event?: string): string {
  const boundary = 'secureshop-' + randomBytes(16).toString('hex');
  const title = event ?? (reset ? 'Contraseña restablecida' : 'Verifica tu inicio de sesión');
  const label = event ? 'Cambio registrado' : reset ? 'Tu nueva contraseña' : 'Tu código de verificación';
  const instruction = event
    ? 'Se registró un cambio en tu cuenta de SecureShop.'
    : reset
      ? 'Usa esta contraseña para iniciar sesión en SecureShop.'
      : 'Ingresa este código en la pantalla de verificación de SecureShop.';
  const note = event
    ? 'Si reconoces esta actividad, puedes ignorar este correo.'
    : reset
      ? 'Cambia la contraseña desde tu perfil después de iniciar sesión.'
      : 'El código vence en <strong>5 minutos</strong> y solo se puede usar una vez.';
  const footer = event
    ? 'Si no reconoces el cambio, comunícate con el administrador de SecureShop.'
    : reset
      ? 'Si no solicitaste el restablecimiento, comunícate con el administrador de SecureShop.'
      : 'Si no solicitaste este código, puedes ignorar este correo.';
  const securityTip = event
    ? 'Si no reconoces esta actividad, contacta de inmediato al administrador.'
    : reset
      ? 'Si no solicitaste este cambio, contacta de inmediato al administrador.'
      : 'Nunca compartas este código. SecureShop no te lo pedirá por teléfono, chat o correo.';
  const preheader = event
    ? `Se registró un cambio en tu cuenta: ${value}`
    : reset
      ? 'Tu nueva contraseña de acceso a SecureShop'
      : `Tu código de verificación es ${value}. Vence en 5 minutos.`;

  const subject = Buffer.from('SecureShop | ' + (event ?? (reset ? 'Contraseña restablecida' : 'Código de verificación'))).toString('base64');
  const plainText = [
    'SecureShop',
    '',
    title,
    '',
    `${label}: ${value}`,
    '',
    note.replace(/<\/?strong>/g, ''),
    footer,
    '',
    'Este correo se envió automáticamente. No respondas a este mensaje.',
  ].join('\r\n');

  const valueStyle = event
    ? 'font-size:16px;letter-spacing:0;line-height:1.5'
    : reset
      ? 'font-size:22px;letter-spacing:1px;line-height:1.35'
      : 'font-size:38px;letter-spacing:8px;line-height:1.2';

  const html = `<!doctype html>
<html lang="es">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="x-apple-disable-message-reformatting">
<title>${title}</title>
</head>
<body style="margin:0;padding:0;background-color:#eef1f8;color:#17213a;font-family:Arial,Helvetica,sans-serif;-webkit-text-size-adjust:100%">
  <div style="display:none;max-height:0;overflow:hidden;opacity:0;color:transparent">${preheader}</div>
  <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="background-color:#eef1f8">
    <tr><td align="center" style="padding:36px 16px">
      <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="max-width:560px;background-color:#ffffff;border:1px solid #dfe3ef;border-radius:18px;overflow:hidden">
        <tr><td style="height:6px;background-color:#6c5ce7;font-size:0;line-height:0">&nbsp;</td></tr>
        <tr><td style="padding:26px 30px;background-color:#241d5c;color:#ffffff">
          <table role="presentation" width="100%" cellspacing="0" cellpadding="0">
            <tr>
              <td width="44" valign="middle">
                <div style="width:40px;height:40px;background-color:#6c5ce7;border-radius:12px;color:#ffffff;font-size:20px;font-weight:bold;text-align:center;line-height:40px">S</div>
              </td>
              <td valign="middle" style="padding-left:12px">
                <div style="font-size:21px;font-weight:bold;letter-spacing:.3px">SecureShop</div>
                <div style="font-size:12px;color:#c9c4ff;letter-spacing:.4px">SEGURIDAD DE TU CUENTA</div>
              </td>
            </tr>
          </table>
        </td></tr>
        <tr><td style="padding:32px 30px 26px">
          <h1 style="margin:0 0 10px;font-size:25px;line-height:1.25;color:#17213a">${title}</h1>
          <p style="margin:0 0 24px;font-size:15px;line-height:1.65;color:#525c74">${instruction}</p>
          <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="margin:0 0 20px">
            <tr><td align="center" style="padding:22px 16px;background-color:#f2f0ff;border:1px dashed #b9b1f2;border-radius:14px">
              <p style="margin:0 0 8px;color:#5a4fb3;font-size:12px;font-weight:bold;letter-spacing:1px;text-transform:uppercase">${label}</p>
              <p style="margin:0;color:#2f256e;font-family:Consolas,'Courier New',monospace;font-weight:bold;${valueStyle};overflow-wrap:anywhere">${value}</p>
            </td></tr>
          </table>
          <p style="margin:0 0 20px;color:#525c74;font-size:14px;line-height:1.65">${note}</p>
          <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="margin:0">
            <tr><td style="padding:14px 16px;background-color:#f7f8fc;border-left:3px solid #6c5ce7;border-radius:0 8px 8px 0">
              <p style="margin:0;color:#46516a;font-size:13px;line-height:1.6"><strong style="color:#2f256e">Consejo de seguridad:</strong> ${securityTip}</p>
            </td></tr>
          </table>
        </td></tr>
        <tr><td style="padding:18px 30px;background-color:#f8f9fd;border-top:1px solid #e5e8f1;color:#6b7488;font-size:12px;line-height:1.6">
          <p style="margin:0 0 4px">${footer}</p>
          <p style="margin:0;color:#8a91a5">Este correo se envió automáticamente. No respondas a este mensaje.</p>
          <p style="margin:8px 0 0;color:#8a91a5">SecureShop · Plataforma segura de compras</p>
        </td></tr>
      </table>
      <p style="margin:18px 0 0;color:#8a91a5;font-size:11px;line-height:1.5">Recibiste este correo porque se solicitó una verificación en tu cuenta.</p>
    </td></tr>
  </table>
</body>
</html>`;

  return [
    `From: SecureShop <${sender}>`,
    `To: ${recipient}`,
    `Subject: =?UTF-8?B?${subject}?=`,
    'MIME-Version: 1.0',
    `Content-Type: multipart/alternative; boundary="${boundary}"`,
    '',
    `--${boundary}`,
    'Content-Type: text/plain; charset=UTF-8',
    'Content-Transfer-Encoding: base64',
    '',
    encodeBody(plainText),
    `--${boundary}`,
    'Content-Type: text/html; charset=UTF-8',
    'Content-Transfer-Encoding: base64',
    '',
    encodeBody(html),
    `--${boundary}--`,
    '',
  ].join('\r\n');
}

@Injectable()
export class GmailSender {
  private readonly logger = new Logger(GmailSender.name);
  private readonly transport: 'gmail' | 'smtp';
  private readonly sender?: string;
  private readonly client?: OAuth2Client;
  private readonly smtp?: Transporter;

  constructor(private readonly config: ConfigService) {
    this.transport = config.get<'gmail' | 'smtp'>('MAIL_TRANSPORT') ?? 'gmail';

    if (this.transport === 'smtp') {
      this.sender = config.get<string>('MAIL_FROM') ?? config.get<string>('SMTP_USER');
      const user = config.get<string>('SMTP_USER');
      const pass = config.get<string>('SMTP_PASS');
      this.smtp = nodemailer.createTransport({
        host: config.get<string>('SMTP_HOST'),
        port: Number(config.get('SMTP_PORT') ?? 465),
        secure: (config.get<string>('SMTP_SECURE') ?? 'true') === 'true',
        ...(user && pass ? { auth: { user, pass } } : {}),
        connectionTimeout: 10000,
        greetingTimeout: 10000,
        socketTimeout: 10000,
      });
      return;
    }

    this.sender = config.get<string>('GMAIL_SENDER_EMAIL');
    this.client = new OAuth2Client({
      clientId: config.get<string>('GOOGLE_CLIENT_ID'),
      clientSecret: config.get<string>('GOOGLE_CLIENT_SECRET'),
    });
    this.client.setCredentials({ refresh_token: config.get<string>('GMAIL_REFRESH_TOKEN') });
  }

  async sendCode(email: string, code: string) {
    if (!/^\d{6}$/.test(code)) throw new ServiceUnavailableException('Código de correo inválido');
    return this.send(email, code, false);
  }

  async sendResetPassword(email: string, password: string) {
    if (!/^[a-zA-Z0-9!@#%+=?_*-]{10,128}$/.test(password)) {
      throw new ServiceUnavailableException('No se pudo preparar la contraseña');
    }
    return this.send(email, password, true);
  }

  isConfigured(): boolean {
    if (this.transport === 'smtp') {
      return Boolean(this.sender && this.config.get('SMTP_HOST'));
    }
    return Boolean(this.config.get('GMAIL_SENDER_EMAIL') && this.config.get('GMAIL_REFRESH_TOKEN'));
  }

  sendAccountNotice(email: string, event: string) {
    const safeEvent = event.replace(/[<>&"']/g, '');
    return this.send(email, safeEvent, false, safeEvent);
  }

  private async send(email: string, value: string, reset: boolean, event?: string) {
    const sender = this.sender;
    if (!sender || !this.isConfigured() || /[\r\n]/.test(email)) {
      throw new ServiceUnavailableException('El envío de códigos por correo no está disponible');
    }

    const message = securityEmail(sender, email, value, reset, event);

    try {
      if (this.transport === 'smtp') {
        await this.smtp!.sendMail({
          envelope: { from: sender, to: email },
          raw: message,
        });
        return;
      }

      await this.client!.request({
        url: 'https://gmail.googleapis.com/gmail/v1/users/me/messages/send',
        method: 'POST',
        data: { raw: Buffer.from(message).toString('base64url') },
        timeout: 10000,
      });
    } catch (error) {
      const detail = error as { code?: string; responseCode?: number; message?: string };
      this.logger.warn(
        `No se pudo enviar el correo (${this.transport}): ` +
        `${detail.code ?? detail.responseCode ?? 'error'} ${detail.message ?? ''}`.trim(),
      );
      throw new ServiceUnavailableException('No se pudo enviar el correo. Intenta nuevamente más tarde');
    }
  }
}
