export class Account {
  constructor(
    public activated: boolean,
    public authorities: string[],
    public email: string,
    public firstName: string | null,
    public langKey: string,
    public lastName: string | null,
    public login: string,
    public imageUrl: string | null,
    /** B9b: permessi effettivi, tutti quelli del catalogo per un amministratore. */
    public permissions?: string[],
  ) {}
}
