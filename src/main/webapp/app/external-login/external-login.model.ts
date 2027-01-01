import dayjs from 'dayjs/esm';

/** Un provider che le pagine sanno mostrare. Quali sono attivi lo decide il server. */
export interface ExternalLoginProvider {
  id: string;
  /** Nome proprio, uguale in ogni lingua. */
  name: string;
  logo: string;
  buttonKey: string;
}

export const EXTERNAL_LOGIN_PROVIDERS: readonly ExternalLoginProvider[] = [
  { id: 'google', name: 'Google', logo: 'content/images/google-g.png', buttonKey: 'externalLogin.button.google' },
];

/** Esito del ritorno dal provider: un accesso riuscito, o un collegamento che l'utente corrente deve confermare. */
export type ExternalLoginCompletion =
  { outcome: 'SIGNED_IN'; id_token: string; rememberMe: boolean } | { outcome: 'LINK_PENDING'; provider: string };

export interface ExternalIdentity {
  provider: string;
  linkedAt: dayjs.Dayjs;
}

export type RestExternalIdentity = Omit<ExternalIdentity, 'linkedAt'> & { linkedAt: string };

export interface ExternalIdentities {
  /** Falso per un amministratore, che entra solo con la password. */
  linkAllowed: boolean;
  identities: ExternalIdentity[];
}

export type RestExternalIdentities = Omit<ExternalIdentities, 'identities'> & { identities: RestExternalIdentity[] };
