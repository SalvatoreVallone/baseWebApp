import { NgTemplateOutlet } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, OnInit, computed, inject, input, signal, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { NgbModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { finalize, forkJoin } from 'rxjs';

import { translationNotFoundMessage } from 'app/config';
import { AccountService } from 'app/core/auth';
import { AlertService, escapeHtmlParams } from 'app/core/util';
import { TranslateDirective } from 'app/shared/language';
import { confirmRoleChange } from '../confirm/role-confirm-dialog';
import { RoleNamePipe } from '../role-name.pipe';
import { RoleProblem, toRoleProblem } from '../role-problem';
import { buildRoleTree, flattenRoleTree, possibleParents } from '../role-tree';
import { ADMINISTRATOR_ROLE, IPermission, IRole, IRoleChange, MANAGE_USERS_PERMISSION } from '../role.model';
import { RoleService } from '../role.service';

/** Un'area del catalogo con i permessi che il ruolo può avere. */
interface PermissionArea {
  area: string;
  areaKey: string;
  permissions: IPermission[];
}

const NAME_MAX_LENGTH = 100;
const DESCRIPTION_MAX_LENGTH = 500;

/** Errori che nascono da dati cambiati dopo l'apertura della pagina: si risolvono rileggendoli. */
const STALE_DATA_PROBLEMS = new Set([
  'error.concurrencyFailure',
  'error.roleParentNotFound',
  'error.roleCycle',
  'error.rolePermissionUnknown',
  'error.rolePermissionNotInParent',
]);

/** Creazione, copia e modifica di un ruolo (B9b): nome, ruolo padre e permessi, fra quelli che ha il padre. */
@Component({
  selector: 'jhi-role-update',
  templateUrl: './role-update.html',
  imports: [NgTemplateOutlet, ReactiveFormsModule, RouterLink, FontAwesomeModule, TranslateDirective, TranslatePipe, RoleNamePipe],
})
export default class RoleUpdate implements OnInit {
  /** Dal percorso: il ruolo da modificare. */
  readonly code = input<string>();
  /** Dalla query: il ruolo da copiare. */
  readonly copy = input<string>();
  /** Dalla query: il padre del ruolo nuovo. */
  readonly parent = input<string>();

  readonly nameMaxLength = NAME_MAX_LENGTH;
  readonly descriptionMaxLength = DESCRIPTION_MAX_LENGTH;
  readonly editForm = new FormGroup({
    name: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.pattern(/[\p{L}\p{N}]/u)] }),
    description: new FormControl('', { nonNullable: true }),
    parentCode: new FormControl<string | null>(ADMINISTRATOR_ROLE),
  });

  readonly roles = signal<IRole[]>([]);
  readonly catalog = signal<IPermission[]>([]);
  /** L'app non dichiara permessi suoi: il catalogo ha solo quello della base. */
  readonly hasOnlyBasePermissions = computed(() => this.catalog().every(({ code }) => code === MANAGE_USERS_PERMISSION));
  /** Il ruolo in modifica, `null` per uno nuovo. */
  readonly role = signal<IRole | null>(null);
  readonly isReady = signal(false);
  readonly isSaving = signal(false);
  readonly problem = signal<RoleProblem | null>(null);
  readonly canReload = computed(() => STALE_DATA_PROBLEMS.has(this.problem()?.key ?? ''));

  readonly parentCode = toSignal(this.editForm.controls.parentCode.valueChanges, { initialValue: ADMINISTRATOR_ROLE });
  readonly parents = computed(() => possibleParents(this.roles(), this.role()?.code));
  /** Le scelte restano anche se il padre cambia: tornando al padre di prima si ritrovano. */
  readonly selected = signal<ReadonlySet<string>>(new Set());
  readonly allowed = computed(() => new Set(this.roles().find(role => role.code === this.parentCode())?.permissions));
  readonly areas = computed(() => this.groupByArea(this.catalog().filter(({ code }) => this.allowed().has(code))));
  /** Permessi scelti che il padre non ha: salvando si perdono. */
  readonly lost = computed(() => this.catalog().filter(({ code }) => this.selected().has(code) && !this.allowed().has(code)));

  /** Permessi spariti dal codice in questo ruolo e in quelli sotto: salvando, il server li toglie da tutti. */
  readonly unknown = computed(() => {
    const role = this.role();
    // Un ruolo amministratore ha tutti i permessi, anche quelli che torneranno, e il server non tocca quelli sotto.
    if (!role || this.parentCode() === null) {
      return [];
    }
    const above = new Set(possibleParents(this.roles(), role.code).map(level => level.role.code));
    const affected = flattenRoleTree(buildRoleTree(this.roles())).filter(level => !above.has(level.role.code));
    return [...new Set(affected.flatMap(level => level.role.unknownPermissions))].sort((first, second) => first.localeCompare(second));
  });

  private readonly heading = viewChild.required<ElementRef<HTMLElement>>('heading');
  private readonly nameField = viewChild<ElementRef<HTMLInputElement>>('nameField');

  private readonly roleService = inject(RoleService);
  private readonly accountService = inject(AccountService);
  private readonly alertService = inject(AlertService);
  private readonly translateService = inject(TranslateService);
  private readonly modalService = inject(NgbModal);
  private readonly router = inject(Router);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.problem.set(null);
    this.isReady.set(false);
    forkJoin([this.roleService.query(), this.roleService.permissions()]).subscribe({
      next: ([roles, catalog]) => this.fill(roles, catalog),
      error: (error: HttpErrorResponse) => this.problem.set(toRoleProblem(error)),
    });
  }

  /** Rilegge i dati su richiesta. Il pulsante usato sparisce con l'errore: il focus passa al titolo, che resta. */
  reload(): void {
    this.heading().nativeElement.focus();
    this.load();
  }

  toggle(code: string, isSelected: boolean): void {
    this.toggleAll([code], isSelected);
  }

  toggleArea(area: PermissionArea, isSelected: boolean): void {
    this.toggleAll(
      area.permissions.map(({ code }) => code),
      isSelected,
    );
  }

  isAreaSelected({ permissions }: PermissionArea): boolean {
    return permissions.every(({ code }) => this.selected().has(code));
  }

  isAreaPartlySelected(area: PermissionArea): boolean {
    return !this.isAreaSelected(area) && area.permissions.some(({ code }) => this.selected().has(code));
  }

  /** Un testo dell'app, o quello indicato se manca: le chiavi dei permessi le scrive chi li dichiara. */
  text(key: string, fallback: string): string {
    const translated: string = this.translateService.instant(key);
    return translated.startsWith(translationNotFoundMessage) ? fallback : translated;
  }

  labels(permissions: IPermission[]): string {
    return permissions.map(({ labelKey, code }) => this.text(labelKey, code)).join(', ');
  }

  /** Rientro dei ruoli nell'elenco dei padri: gli spazi normali in un'opzione non si vedono. */
  indent(depth: number): string {
    return '\u00a0\u00a0\u00a0'.repeat(depth);
  }

  save(): void {
    // Il pulsante non è `disabled` durante il salvataggio, per non perdere il focus: il secondo clic si ferma qui.
    if (this.isSaving()) {
      return;
    }
    this.problem.set(null);
    if (this.editForm.invalid) {
      this.editForm.markAllAsTouched();
      // Il pulsante è in fondo: senza spostarsi, l'errore sul nome resterebbe fuori dallo schermo.
      this.nameField()?.nativeElement.focus();
      return;
    }
    if (this.editForm.controls.parentCode.value === null && !this.role()?.administrator) {
      confirmRoleChange(this.modalService, { kind: 'administrator' }).subscribe(() => this.send(true, false));
    } else {
      this.send(false, false);
    }
  }

  private send(confirmAdministrator: boolean, confirmCascade: boolean): void {
    const { name, description, parentCode } = this.editForm.getRawValue();
    const role = this.role();
    const change: IRoleChange = {
      name: name.trim(),
      description: description.trim() || null,
      parentCode,
      permissions: [...this.selected()].filter(code => this.allowed().has(code)),
      confirmAdministrator,
      confirmCascade,
    };
    this.isSaving.set(true);
    (role ? this.roleService.update(role.code, { ...change, version: role.version }) : this.roleService.create(change))
      .pipe(finalize(() => this.isSaving.set(false)))
      .subscribe({
        next: saved => this.onSaved(saved),
        error: (error: HttpErrorResponse) => this.onSaveError(toRoleProblem(error), confirmAdministrator),
      });
  }

  private onSaved({ name }: IRole): void {
    this.alertService.addAlert({ type: 'success', translationKey: 'roles.saved', translationParams: escapeHtmlParams({ name }) });
    // Chi modifica può avere questo ruolo.
    this.accountService.refreshAccess();
    this.router.navigate(['/admin/roles']);
  }

  private onSaveError(problem: RoleProblem, confirmAdministrator: boolean): void {
    if (problem.key === 'error.roleCascadeNotConfirmed') {
      confirmRoleChange(this.modalService, { kind: 'cascade', roles: problem.params.roles as string[] }).subscribe(() =>
        this.send(confirmAdministrator, true),
      );
      return;
    }
    const { permissions } = problem.params;
    if (Array.isArray(permissions)) {
      // Il server indica i codici: chi legge conosce i nomi.
      const labels = permissions.map((code: string) => this.labels(this.catalog().filter(permission => permission.code === code)) || code);
      this.problem.set({ ...problem, params: { ...problem.params, permissions: labels } });
    } else {
      this.problem.set(problem);
    }
  }

  private toggleAll(codes: string[], isSelected: boolean): void {
    this.selected.update(current => {
      const next = new Set(current);
      for (const code of codes) {
        if (isSelected) {
          next.add(code);
        } else {
          next.delete(code);
        }
      }
      return next;
    });
  }

  private groupByArea(permissions: IPermission[]): PermissionArea[] {
    const areas = new Map<string, PermissionArea>();
    for (const permission of permissions) {
      const { area, areaKey } = permission;
      const group = areas.get(area) ?? { area, areaKey, permissions: [] };
      group.permissions.push(permission);
      areas.set(area, group);
    }
    return [...areas.values()];
  }

  private fill(roles: IRole[], catalog: IPermission[]): void {
    this.roles.set(roles);
    this.catalog.set(catalog);
    const sourceCode = this.code() ?? this.copy();
    const source = roles.find(role => role.code === sourceCode);
    if (sourceCode && !source) {
      this.problem.set({ key: 'error.roleNotFound', params: {} });
      return;
    }
    if (source?.system) {
      this.problem.set({ key: 'error.roleSystem', params: {} });
      return;
    }
    this.role.set(this.code() ? source! : null);
    this.selected.set(new Set(source?.permissions));
    this.editForm.reset({
      name: source ? this.sourceName(source) : '',
      description: source?.description ?? '',
      parentCode: source ? source.parentCode : this.initialParent(),
    });
    this.isReady.set(true);
  }

  private sourceName({ name }: IRole): string {
    return this.code() ? name : (this.translateService.instant('roles.copyName', { name }) as string).slice(0, NAME_MAX_LENGTH);
  }

  private initialParent(): string {
    const parent = this.parent();
    return this.parents().find(({ role }) => role.code === parent)?.role.code ?? ADMINISTRATOR_ROLE;
  }
}
