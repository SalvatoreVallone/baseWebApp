import { ADMINISTRATOR_ROLE, IRole } from './role.model';

/** Un ruolo con quelli che gli stanno sotto. */
export interface RoleNode {
  role: IRole;
  children: RoleNode[];
}

/** Un ruolo e quanti ne ha sopra, per rientrare un elenco. */
export interface RoleLevel {
  role: IRole;
  depth: number;
}

/** L'albero dei ruoli, `ROLE_ADMIN` per primo. `ROLE_USER` ne sta fuori: non è amministratore e non ha un padre. */
export function buildRoleTree(roles: IRole[]): RoleNode[] {
  const below = (parentCode: string | null): RoleNode[] =>
    roles.filter(role => role.parentCode === parentCode).map(role => ({ role, children: below(role.code) }));
  return below(null)
    .filter(({ role }) => role.administrator)
    .sort((first, second) => Number(second.role.code === ADMINISTRATOR_ROLE) - Number(first.role.code === ADMINISTRATOR_ROLE));
}

/** L'albero come elenco: ogni ruolo è seguito da quelli che gli stanno sotto. */
export function flattenRoleTree(nodes: RoleNode[], depth = 0): RoleLevel[] {
  return nodes.flatMap(({ role, children }) => [{ role, depth }, ...flattenRoleTree(children, depth + 1)]);
}

/** I ruoli che possono stare sopra a un altro: tutto l'albero, tranne il ruolo stesso e quelli che gli stanno sotto. */
export function possibleParents(roles: IRole[], code?: string): RoleLevel[] {
  const prune = (nodes: RoleNode[]): RoleNode[] =>
    nodes.filter(({ role }) => role.code !== code).map(({ role, children }) => ({ role, children: prune(children) }));
  return flattenRoleTree(prune(buildRoleTree(roles)));
}
