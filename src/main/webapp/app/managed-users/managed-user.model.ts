import dayjs from 'dayjs/esm';

import { RoleSummary } from 'app/admin/roles/role.model';

/** Un utente gestibile, come lo restituisce `GET /api/v1/managed-users` (B9c). */
export interface IManagedUser {
  login: string;
  firstName: string | null;
  lastName: string | null;
  email: string | null;
  activated: boolean;
  langKey: string | null;
  createdDate: dayjs.Dayjs | null;
  /** Codici dei ruoli. */
  roles: string[];
}

/** La stessa cosa in JSON, con la data come testo. */
export type RestManagedUser = Omit<IManagedUser, 'createdDate'> & { createdDate: string | null };

/** I dati inviati per creare un utente. */
export interface INewManagedUser {
  login: string;
  firstName: string | null;
  lastName: string | null;
  email: string;
  langKey: string;
  roles: string[];
}

/** Un ruolo che chi usa la pagina può assegnare. */
export type AssignableRole = RoleSummary;
