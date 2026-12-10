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
  Req,
} from '@nestjs/common';

import type { Request } from 'express';
import { Throttle } from '@nestjs/throttler';
import { CreateUserRoleDto } from './dto/create-user-role.dto.js';
import { UpdateUserRoleDto } from './dto/update-user-role.dto.js';
import { UserRolesService } from './user-roles.service.js';
import { Roles } from '../auth/decorators/roles/roles.decorator.js';
import { CurrentUser } from '../auth/decorators/current-user/current-user.decorator.js';
import type { AuthenticatedUser } from '../auth/interfaces/authenticated-user/authenticated-user.interface.js';
import { auditContext } from '../audit/audit-context.js';
import { AUDIT_SUCCESS_MESSAGE } from '../audit/audit.constants.js';

@Controller('user-roles')
export class UserRolesController {
  constructor(private readonly userRolesService: UserRolesService) {}

  @Post()
  @Roles('ADMIN')
  @Throttle({
    default: {
      limit: 20,
      ttl: 60_000,
    },
  })
  async create(
    @CurrentUser() actor: AuthenticatedUser,
    @Req() request: Request,
    @Body()
    dto: CreateUserRoleDto,
  ) {
    const assignment = await this.userRolesService.create(
      dto,
      auditContext(actor, request),
    );

    return {
      message: AUDIT_SUCCESS_MESSAGE,
      data: assignment,
    };
  }

  @Get('user/:userId')
  @Roles('ADMIN')
  findByUser(
    @Param(
      'userId',
      new ParseUUIDPipe({
        version: '4',
      }),
    )
    userId: string,
  ) {
    return this.userRolesService.findByUser(userId);
  }

  @Patch(':userId/:roleId')
  @Roles('ADMIN')
  @HttpCode(HttpStatus.OK)
  async update(
    @CurrentUser() actor: AuthenticatedUser,
    @Req() request: Request,
    @Param('userId', new ParseUUIDPipe({ version: '4' })) userId: string,
    @Param('roleId', new ParseUUIDPipe({ version: '4' })) roleId: string,
    @Body() dto: UpdateUserRoleDto,
  ) {
    await this.userRolesService.update(
      userId,
      roleId,
      dto,
      auditContext(actor, request),
    );

    return { message: AUDIT_SUCCESS_MESSAGE };
  }

  @Delete(':userId/:roleId')
  @Roles('ADMIN')
  @HttpCode(HttpStatus.OK)
  async remove(
    @CurrentUser() actor: AuthenticatedUser,
    @Req() request: Request,
    @Param(
      'userId',
      new ParseUUIDPipe({
        version: '4',
      }),
    )
    userId: string,

    @Param(
      'roleId',
      new ParseUUIDPipe({
        version: '4',
      }),
    )
    roleId: string,
  ) {
    await this.userRolesService.remove(
      userId,
      roleId,
      auditContext(actor, request),
    );

    return { message: AUDIT_SUCCESS_MESSAGE };
  }
}
