import {
  Body,
  Controller,
  Delete,
  Get,
  HttpCode,
  HttpStatus,
  Param,
  ParseUUIDPipe,
  Patch,
  Post,
  Query,
  Req,
} from '@nestjs/common';

import type { Request } from 'express';
import { Throttle } from '@nestjs/throttler';
import { Public } from '../auth/decorators/public/public.decorator.js';
import { RegisterUserDto } from './dto/register-user.dto.js';
import { CreateUserDto } from './dto/create-user.dto.js';
import { UpdateUserDto } from './dto/update-user.dto.js';
import { ChangePasswordDto } from './dto/change-password.dto.js';
import { UpdateProfileDto } from './dto/update-profile.dto.js';
import { PreviewUsernameDto } from './dto/preview-username.dto.js';
import { CurrentUser } from '../auth/decorators/current-user/current-user.decorator.js';
import type { AuthenticatedUser } from '../auth/interfaces/authenticated-user/authenticated-user.interface.js';
import { UsersService } from './users.service.js';
import { CedulaPipe } from '../common/pipes/cedula/cedula.pipe.js';
import { PaginationQueryDto } from '../common/dto/pagination-query.dto/pagination-query.dto.js';
import { Roles } from '../auth/decorators/roles/roles.decorator.js';
import { auditContext } from '../audit/audit-context.js';
import { AUDIT_SUCCESS_MESSAGE } from '../audit/audit.constants.js';

@Controller('users')
export class UsersController {
  constructor(private readonly usersService: UsersService) {}

  @Public()
  @Post('register')
  @Throttle({ default: { limit: 5, ttl: 60_000 } })
  register(@Body() dto: RegisterUserDto) {
    return this.usersService.register(dto);
  }

  @Post()
  @Roles('ADMIN')
  @Throttle({
    default: {
      limit: 10,
      ttl: 60_000,
    },
  })
  async create(
    @CurrentUser() actor: AuthenticatedUser,
    @Req() request: Request,
    @Body()
    dto: CreateUserDto,
  ) {
    const user = await this.usersService.create(
      dto,
      auditContext(actor, request),
    );

    return {
      message: AUDIT_SUCCESS_MESSAGE,
      data: user,
    };
  }

  @Post('username-preview')
  @Roles('ADMIN')
  @HttpCode(HttpStatus.OK)
  previewUsername(@Body() { nombres, apellidos }: PreviewUsernameDto) {
    return this.usersService.previewUsername(nombres, apellidos);
  }

  @Get()
  @Roles('ADMIN')
  findAll(
    @Query()
    pagination: PaginationQueryDto,
  ) {
    return this.usersService.findAll(pagination);
  }

  @Get('cedula/:cedula')
  @Roles('ADMIN')
  findByCedula(
    @Param('cedula', CedulaPipe)
    cedula: string,
  ) {
    return this.usersService.findByCedula(cedula);
  }

  @Get('me')
  async profile(@CurrentUser() user: AuthenticatedUser) {
    return { ...(await this.usersService.getProfile(user.userId)), roles: user.roles };
  }

  @Patch('me')
  updateProfile(@CurrentUser() user: AuthenticatedUser, @Body() dto: UpdateProfileDto) {
    return this.usersService.updateProfile(user.userId, dto);
  }

  @Patch('me/password')
  @Throttle({ default: { limit: 5, ttl: 60_000 } })
  @HttpCode(HttpStatus.NO_CONTENT)
  changePassword(@CurrentUser() user: AuthenticatedUser, @Body() dto: ChangePasswordDto) {
    return this.usersService.changePassword(user.userId, dto);
  }

  @Get(':id')
  @Roles('ADMIN')
  findOne(
    @Param(
      'id',
      new ParseUUIDPipe({
        version: '4',
      }),
    )
    id: string,
  ) {
    return this.usersService.findOne(id);
  }

  @Get(':id/avatar')
  @Roles('ADMIN')
  avatar(@Param('id', new ParseUUIDPipe({ version: '4' })) id: string) {
    return this.usersService.getAvatar(id);
  }

  @Patch(':id')
  @Roles('ADMIN')
  async update(
    @CurrentUser() actor: AuthenticatedUser,
    @Req() request: Request,
    @Param(
      'id',
      new ParseUUIDPipe({
        version: '4',
      }),
    )
    id: string,

    @Body()
    dto: UpdateUserDto,
  ) {
    const user = await this.usersService.update(
      id,
      dto,
      auditContext(actor, request),
    );

    return {
      message: AUDIT_SUCCESS_MESSAGE,
      data: user,
    };
  }

  @Patch(':id/password')
  @Roles('ADMIN')
  @Throttle({ default: { limit: 10, ttl: 60_000 } })
  @HttpCode(HttpStatus.OK)
  async resetPassword(
    @CurrentUser() actor: AuthenticatedUser,
    @Req() request: Request,
    @Param('id', new ParseUUIDPipe({ version: '4' })) id: string,
  ) {
    await this.usersService.resetPassword(
      id,
      auditContext(actor, request),
    );

    return { message: AUDIT_SUCCESS_MESSAGE };
  }

  @Delete(':id')
  @Roles('ADMIN')
  @HttpCode(HttpStatus.OK)
  async remove(
    @CurrentUser() actor: AuthenticatedUser,
    @Req() request: Request,
    @Param(
      'id',
      new ParseUUIDPipe({
        version: '4',
      }),
    )
    id: string,
  ) {
    await this.usersService.remove(
      id,
      auditContext(actor, request),
    );

    return { message: AUDIT_SUCCESS_MESSAGE };
  }
}
