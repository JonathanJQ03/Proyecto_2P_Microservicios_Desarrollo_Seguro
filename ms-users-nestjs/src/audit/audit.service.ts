import { Injectable } from '@nestjs/common';
import { InjectRepository } from '@nestjs/typeorm';
import { EntityManager, Repository } from 'typeorm';

import { AuditLog } from './audit-log.entity.js';

export interface AuditEvent {
  actorId: string;
  actorUsername: string;
  action: string;
  targetUserId?: string;
  targetUsername?: string;
  roleId?: string;
  roleName?: string;
  details?: Record<string, unknown>;
  ip?: string;
  userAgent?: string;
  requestId?: string;
}

@Injectable()
export class AuditService {
  constructor(
    @InjectRepository(AuditLog)
    private readonly repository: Repository<AuditLog>,
  ) {}

  /*
   * Se usa el mismo EntityManager de la transacción
   * para que la acción y su auditoría sean atómicas.
   */
  async record(manager: EntityManager, event: AuditEvent): Promise<void> {
    const repository = manager.getRepository(AuditLog);

    await repository.save(
      repository.create({
        actorId: event.actorId,
        actorUsername: event.actorUsername,
        action: event.action,
        targetUserId: event.targetUserId ?? null,
        targetUsername: event.targetUsername ?? null,
        roleId: event.roleId ?? null,
        roleName: event.roleName ?? null,
        details: event.details ?? null,
        ip: event.ip ?? null,
        userAgent: event.userAgent ?? null,
        requestId: event.requestId ?? null,
      }),
    );
  }

  /*
   * Solo para procesos que no tienen una transacción abierta.
   * No se expone ningún método de consulta, actualización o borrado.
   */
  async recordStandalone(event: AuditEvent): Promise<void> {
    await this.repository.manager.transaction((manager) => this.record(manager, event));
  }
}
