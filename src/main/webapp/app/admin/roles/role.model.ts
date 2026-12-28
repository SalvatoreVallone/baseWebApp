import { Authority } from 'app/shared/jhipster/constants';

/** Codici dei ruoli di sistema, come stringhe da confrontare con `IRole.code`. */
export const ADMINISTRATOR_ROLE: string = Authority.ADMIN;
export const REGISTERED_USER_ROLE: string = Authority.USER;

/** Un ruolo come lo restituisce `GET /api/v1/roles` (B9b). */
export interface IRole {
  /** Codice assegnato agli utenti, che non cambia rinominando il ruolo. */
  code: string;
  name: string;
  description: string | null;
  /** Codice del ruolo padre; `null` per i ruoli amministratore e per `ROLE_USER`. */
  parentCode: string | null;
  system: boolean;
  administrator: boolean;
  permissions: string[];
  /** Permessi salvati che non esistono più nel codice: si ignorano. */
  unknownPermissions: string[];
  userCount: number;
  version: number | null;
}

/** Ciò che basta per mostrare un ruolo e assegnarlo: è tutto quello che vede chi gestisce gli utenti senza essere amministratore (B9c). */
export type RoleSummary = Pick<IRole, 'code' | 'name' | 'description' | 'parentCode' | 'administrator'>;

/** I dati inviati per creare o modificare un ruolo. */
export interface IRoleChange {
  name: string;
  description: string | null;
  parentCode: string | null;
  permissions: string[];
  confirmAdministrator: boolean;
  confirmCascade: boolean;
  /** Versione letta, obbligatoria in modifica. */
  version?: number | null;
}

/** L'unico permesso che dichiara la base (B9c): gli altri li dichiara l'app. */
export const MANAGE_USERS_PERMISSION = 'users.manage';

/** Un permesso del catalogo, con le chiavi dei suoi testi. */
export interface IPermission {
  code: string;
  area: string;
  areaKey: string;
  labelKey: string;
  descriptionKey: string;
}
