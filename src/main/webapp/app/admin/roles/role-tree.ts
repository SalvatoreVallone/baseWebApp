import { ADMINISTRATOR_ROLE, IRole, RoleSummary } from './role.model';

/** Un ruolo con quelli che gli stanno sotto. */
export interface RoleNode<R extends RoleSummary = IRole> {
  role: R;
  children: RoleNode<R>[];
}

/** Un ruolo e quanti ne ha sopra, per rientrare un elenco. */
export interface RoleLevel<R extends RoleSummary = IRole> {
  role: R;
  depth: number;
}

/** L'albero dei ruoli, `ROLE_ADMIN` per primo. `ROLE_USER` ne sta fuori: non è amministratore e non ha un padre. */
export function buildRoleTree(roles: IRole[]): RoleNode[] {
  return nodesOf(roles, role => role.parentCode === null)
    .filter(({ role }) => role.administrator)
    .sort((first, second) => Number(second.role.code === ADMINISTRATOR_ROLE) - Number(first.role.code === ADMINISTRATOR_ROLE));
}

/** I rami di un elenco che non contiene tutto l'albero (B9c): in cima ci sono i ruoli il cui padre non è nell'elenco. */
export function buildRoleBranches<R extends RoleSummary>(roles: R[]): RoleNode<R>[] {
  return nodesOf(roles, role => !roles.some(({ code }) => code === role.parentCode));
}

/** L'albero come elenco: ogni ruolo è seguito da quelli che gli stanno sotto. */
export function flattenRoleTree<R extends RoleSummary>(nodes: RoleNode<R>[], depth = 0): RoleLevel<R>[] {
  return nodes.flatMap(({ role, children }) => [{ role, depth }, ...flattenRoleTree(children, depth + 1)]);
}

/** I ruoli che possono stare sopra a un altro: tutto l'albero, tranne il ruolo stesso e quelli che gli stanno sotto. */
export function possibleParents(roles: IRole[], code?: string): RoleLevel[] {
  const prune = (nodes: RoleNode[]): RoleNode[] =>
    nodes.filter(({ role }) => role.code !== code).map(({ role, children }) => ({ role, children: prune(children) }));
  return flattenRoleTree(prune(buildRoleTree(roles)));
}

function nodesOf<R extends RoleSummary>(roles: R[], isTop: (role: R) => boolean): RoleNode<R>[] {
  const toNode = (role: R): RoleNode<R> => ({ role, children: roles.filter(({ parentCode }) => parentCode === role.code).map(toNode) });
  return roles.filter(isTop).map(toNode);
}
