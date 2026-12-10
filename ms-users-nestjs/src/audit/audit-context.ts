import type { Request } from 'express';

import type { AuthenticatedUser } from '../auth/interfaces/authenticated-user/authenticated-user.interface.js';

export interface AuditContext {
  actorId: string;
  actorUsername: string;
  ip?: string;
  userAgent?: string;
  requestId?: string;
}

type RequestWithId = Request & {
  requestId?: string;
};

export function auditContext(
  actor: AuthenticatedUser,
  request: Request,
): AuditContext {
  return {
    actorId: actor.userId,
    actorUsername: actor.username,
    ip: request.ip ?? request.socket.remoteAddress,
    userAgent: request.get('user-agent'),
    requestId: (request as RequestWithId).requestId,
  };
}
