import { ConflictException } from '@nestjs/common';
import { EntityManager } from 'typeorm';

import { UserRole } from '../../user-roles/entities/user-role.entity.js';

export function isAdminRole(roleName: string | null | undefined): boolean {
  return roleName?.toUpperCase() === 'ADMIN';
}

export async function activeRoleNames(
  manager: EntityManager,
  userId: string,
): Promise<string[]> {
  const assignments = await manager.find(UserRole, {
    where: { userId, estado: true },
    relations: { role: true },
  });

  return assignments
    .filter(
      (assignment) =>
        assignment.role &&
        assignment.role.estado &&
        !assignment.role.fechaEliminacion,
    )
    .map((assignment) => assignment.role.rol.toUpperCase());
}

export async function activeAdminCount(
  manager: EntityManager,
  excludeUserId?: string,
): Promise<number> {
  const query = manager
    .createQueryBuilder(UserRole, 'userRole')
    .innerJoin('userRole.role', 'role')
    .innerJoin('userRole.user', 'u')
    .where('userRole.estado = :active', { active: true })
    .andWhere('role.estado = :active', { active: true })
    .andWhere('role.fechaEliminacion IS NULL')
    .andWhere('u.estado = :active', { active: true })
    .andWhere('u.fechaEliminacion IS NULL')
    .andWhere('UPPER(role.rol) = :adminRole', { adminRole: 'ADMIN' });

  if (excludeUserId) {
    query.andWhere('userRole.userId != :excludeUserId', { excludeUserId });
  }

  return query.getCount();
}

export async function hasActiveAdminRole(
  manager: EntityManager,
  userId: string,
): Promise<boolean> {
  const count = await manager
    .createQueryBuilder(UserRole, 'userRole')
    .innerJoin('userRole.role', 'role')
    .where('userRole.userId = :userId', { userId })
    .andWhere('userRole.estado = :active', { active: true })
    .andWhere('role.estado = :active', { active: true })
    .andWhere('role.fechaEliminacion IS NULL')
    .andWhere('UPPER(role.rol) = :adminRole', { adminRole: 'ADMIN' })
    .getCount();

  return count > 0;
}

export function assertAdminExclusivity(
  activeRoles: string[],
  targetRole: string,
): void {
  const targetIsAdmin = isAdminRole(targetRole);
  const hasAdmin = activeRoles.some(isAdminRole);
  const hasOtherRole = activeRoles.some((role) => !isAdminRole(role));

  if (targetIsAdmin && hasOtherRole) {
    throw new ConflictException(
      'El rol ADMIN no puede combinarse con otros roles',
    );
  }

  if (hasAdmin && !targetIsAdmin) {
    throw new ConflictException('Un ADMIN no puede tener otros roles');
  }
}
