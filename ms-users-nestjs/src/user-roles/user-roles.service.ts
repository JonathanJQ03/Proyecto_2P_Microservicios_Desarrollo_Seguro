import {
  ConflictException,
  ForbiddenException,
  Injectable,
  NotFoundException,
} from '@nestjs/common';

import { InjectRepository } from '@nestjs/typeorm';

import {
  EntityManager,
  IsNull,
  QueryFailedError,
  Repository,
} from 'typeorm';

import { UsersService } from '../users/users.service.js';

import { UpdateUserRoleDto } from './dto/update-user-role.dto.js';
import { CreateUserRoleDto } from './dto/create-user-role.dto.js';

import { User } from '../users/entities/user.entity.js';
import { Role } from '../roles/entities/role.entity.js';
import { UserNotices } from '../users/user-notices.service.js';
import { UserRole } from './entities/user-role.entity.js';

import { AuditService } from '../audit/audit.service.js';
import { AuditAction } from '../audit/audit.constants.js';
import type { AuditContext } from '../audit/audit-context.js';
import {
  activeAdminCount,
  activeRoleNames,
  assertAdminExclusivity,
  isAdminRole,
} from '../common/security/admin-policy.js';

@Injectable()
export class UserRolesService {
  constructor(
    @InjectRepository(UserRole)
    private readonly userRolesRepository: Repository<UserRole>,

    private readonly usersService: UsersService,

    private readonly notices: UserNotices,
    private readonly audit: AuditService,
  ) {}

  async create(dto: CreateUserRoleDto, context: AuditContext) {
    if (dto.userId === context.actorId) {
      throw new ForbiddenException('No puedes modificar tus propios roles');
    }

    if (!(await this.usersService.exists(dto.userId))) {
      throw new NotFoundException('Usuario no encontrado');
    }

    const relation = this.userRolesRepository.create(dto);

    try {
      return await this.userRolesRepository.manager.transaction(async (manager) => {
        const user = await this.lockUser(manager, dto.userId);
        const role = await this.findActiveRole(manager, dto.roleId);
        const activeRoles = await activeRoleNames(manager, dto.userId);

        assertAdminExclusivity(activeRoles, role.rol);

        await manager.insert(UserRole, relation);
        await this.notices.enqueue(manager, user.email, 'Rol asignado a tu cuenta');

        await this.audit.record(manager, {
          ...context,
          action: AuditAction.USER_ROLE_ASSIGNED,
          targetUserId: user.id,
          targetUsername: user.username,
          roleId: role.id,
          roleName: role.rol,
          details: {
            assignedRole: role.rol,
            previousRoles: activeRoles,
          },
        });

        return manager.findOneByOrFail(UserRole, {
          userId: dto.userId,
          roleId: dto.roleId,
        });
      });
    } catch (error) {
      if (
        error instanceof QueryFailedError &&
        (error.driverError as { code?: string })?.code === '23505'
      ) {
        throw new ConflictException('El usuario ya posee este rol');
      }

      throw error;
    }
  }

  async findByUser(userId: string) {
    const exists = await this.usersService.exists(userId);

    if (!exists) {
      throw new NotFoundException('Usuario no encontrado');
    }

    return this.userRolesRepository.find({
      where: {
        userId,
      },

      relations: {
        role: true,
      },

      order: {
        fechaAsignacion: 'DESC',
      },
    });
  }

  async update(
    userId: string,
    roleId: string,
    dto: UpdateUserRoleDto,
    context: AuditContext,
  ): Promise<void> {
    if (userId === context.actorId) {
      throw new ForbiddenException('No puedes modificar tus propios roles');
    }

    try {
      await this.userRolesRepository.manager.transaction(async (manager) => {
        const user = await this.lockUser(manager, userId);
        const previous = await manager.findOne(UserRole, {
          where: { userId, roleId },
          relations: { role: true },
        });

        if (!previous) {
          throw new NotFoundException('La asignación usuario-rol no existe');
        }

        const targetRole = await this.findActiveRole(manager, dto.roleId);

        if (previous.roleId === dto.roleId && previous.estado === dto.estado) {
          return;
        }

        const activeRoles = await activeRoleNames(manager, userId);
        const previousRoleName = previous.role?.rol?.toUpperCase();
        const nextRoles = activeRoles.filter(
          (role) => role !== previousRoleName,
        );

        if (dto.estado) {
          nextRoles.push(targetRole.rol.toUpperCase());
          assertAdminExclusivity(nextRoles, targetRole.rol);
        }

        const losesAdmin =
          previous.estado &&
          isAdminRole(previous.role?.rol) &&
          (dto.roleId !== previous.roleId || dto.estado === false);

        if (losesAdmin && (await activeAdminCount(manager, userId)) === 0) {
          throw new ConflictException(
            'No se puede quitar ni desactivar el último ADMIN activo',
          );
        }

        await manager.update(UserRole, { userId, roleId }, dto);
        await this.notices.enqueue(
          manager,
          user.email,
          'Asignación de rol actualizada',
        );

        await this.audit.record(manager, {
          ...context,
          action: AuditAction.USER_ROLE_UPDATED,
          targetUserId: user.id,
          targetUsername: user.username,
          roleId: targetRole.id,
          roleName: targetRole.rol,
          details: {
            previousRoleId: previous.roleId,
            previousRole: previous.role?.rol ?? null,
            previousStatus: previous.estado,
            newRoleId: dto.roleId,
            newRole: targetRole.rol,
            newStatus: dto.estado,
          },
        });
      });
    } catch (error) {
      if (
        error instanceof QueryFailedError &&
        (error.driverError as { code?: string }).code === '23505'
      ) {
        throw new ConflictException('El usuario ya posee este rol');
      }

      throw error;
    }
  }

  async remove(
    userId: string,
    roleId: string,
    context: AuditContext,
  ): Promise<void> {
    if (userId === context.actorId) {
      throw new ForbiddenException('No puedes modificar tus propios roles');
    }

    await this.userRolesRepository.manager.transaction(async (manager) => {
      const user = await this.lockUser(manager, userId);
      const assignment = await manager.findOne(UserRole, {
        where: { userId, roleId },
        relations: { role: true },
      });

      if (!assignment) {
        throw new NotFoundException('La asignación usuario-rol no existe');
      }

      if (assignment.estado && isAdminRole(assignment.role?.rol)) {
        const otherAdmins = await activeAdminCount(manager, userId);

        if (otherAdmins === 0) {
          throw new ConflictException(
            'No se puede quitar ni desactivar el último ADMIN activo',
          );
        }
      }

      await manager.delete(UserRole, { userId, roleId });
      await this.notices.enqueue(manager, user.email, 'Rol retirado de tu cuenta');

      await this.audit.record(manager, {
        ...context,
        action: AuditAction.USER_ROLE_REMOVED,
        targetUserId: user.id,
        targetUsername: user.username,
        roleId: assignment.roleId,
        roleName: assignment.role?.rol ?? null,
        details: {
          removedRole: assignment.role?.rol ?? null,
        },
      });
    });
  }

  private async lockUser(
    manager: EntityManager,
    userId: string,
  ): Promise<User> {
    const user = await manager.findOne(User, {
      where: { id: userId },
      lock: { mode: 'pessimistic_write' },
    });

    if (!user) {
      throw new NotFoundException('Usuario no encontrado');
    }

    return user;
  }

  private async findActiveRole(
    manager: EntityManager,
    roleId: string,
  ): Promise<Role> {
    const role = await manager.findOne(Role, {
      where: {
        id: roleId,
        estado: true,
        fechaEliminacion: IsNull(),
      },
    });

    if (!role) {
      throw new NotFoundException('Rol activo no encontrado');
    }

    return role;
  }
}
