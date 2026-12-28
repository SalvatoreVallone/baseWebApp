import { type Mock, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { fas } from '@fortawesome/free-solid-svg-icons';
import { NgbModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { provideTranslateService } from '@ngx-translate/core';
import { Subject, of, throwError } from 'rxjs';

import { AccountService } from 'app/core/auth';
import { AlertService } from 'app/core/util';
import { RoleConfirmation } from '../confirm/role-confirm-dialog';
import { IRole } from '../role.model';
import { aPermission, aRole, sampleCatalog, sampleRoles } from '../role.test-samples';
import { RoleService } from '../role.service';

import RoleUpdate from './role-update';

describe('Role editor (B9b)', () => {
  let fixture: ComponentFixture<RoleUpdate>;
  let comp: RoleUpdate;
  let page: HTMLElement;
  let service: { query: Mock; permissions: Mock; create: Mock; update: Mock };
  let refreshAccess: Mock;
  let dialog: { componentInstance: { confirmation?: RoleConfirmation }; closed: Subject<boolean> };
  let open: Mock;
  let navigate: Mock;

  beforeEach(() => {
    service = {
      query: vi.fn(() => of(sampleRoles)),
      permissions: vi.fn(() => of(sampleCatalog)),
      create: vi.fn(() => of(sampleRoles[2])),
      update: vi.fn(() => of(sampleRoles[3])),
    };
    refreshAccess = vi.fn();
    dialog = { componentInstance: {}, closed: new Subject() };
    open = vi.fn(() => dialog);
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideRouter([]),
        { provide: RoleService, useValue: service },
        { provide: AccountService, useValue: { refreshAccess } },
        { provide: NgbModal, useValue: { open } },
      ],
    });
    TestBed.inject(FaIconLibrary).addIconPacks(fas);
    navigate = vi.fn();
    vi.spyOn(TestBed.inject(Router), 'navigate').mockImplementation(navigate);
  });

  function render(inputs: Record<string, string> = {}): void {
    fixture = TestBed.createComponent(RoleUpdate);
    for (const [name, value] of Object.entries(inputs)) {
      fixture.componentRef.setInput(name, value);
    }
    comp = fixture.componentInstance;
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;
  }

  const offered = (): (string | undefined)[] =>
    Array.from(page.querySelectorAll<HTMLInputElement>('[data-cy="permission"]')).map(box => box.dataset.permission);
  const checked = (): (string | undefined)[] =>
    Array.from(page.querySelectorAll<HTMLInputElement>('[data-cy="permission"]:checked')).map(box => box.dataset.permission);
  const shown = (name: string): HTMLElement | null => page.querySelector<HTMLElement>(`[data-cy="${name}"]`);

  function chooseParent(code: string | null): void {
    comp.editForm.controls.parentCode.setValue(code);
    fixture.detectChanges();
  }

  const refuse = (status: number, message: string, params: unknown = {}): (() => unknown) =>
    vi.fn(() => throwError(() => new HttpErrorResponse({ status, error: { message, params } })));

  it('should start a new role below the administrator, without permissions', () => {
    render();

    expect(comp.editForm.getRawValue()).toEqual({ name: '', description: '', parentCode: 'ROLE_ADMIN' });
    expect(offered()).toEqual(['invoices.read', 'invoices.write', 'menus.edit']);
    expect(checked()).toEqual([]);
  });

  it('should start below the role chosen in the list', () => {
    render({ parent: 'ROLE_C_1' });

    expect(comp.editForm.controls.parentCode.value).toBe('ROLE_C_1');
    expect(offered()).toEqual(['invoices.read', 'invoices.write']);
  });

  it('should ignore a parent that cannot have roles below', () => {
    render({ parent: 'ROLE_USER' });

    expect(comp.editForm.controls.parentCode.value).toBe('ROLE_ADMIN');
  });

  it('should save the trimmed name and the chosen permissions, then go back to the list', () => {
    render();
    comp.editForm.patchValue({ name: ' Clerk ', description: '  ' });
    page.querySelector<HTMLInputElement>('[data-permission="invoices.read"]')!.click();
    comp.save();

    expect(service.create).toHaveBeenCalledWith({
      name: 'Clerk',
      description: null,
      parentCode: 'ROLE_ADMIN',
      permissions: ['invoices.read'],
      confirmAdministrator: false,
      confirmCascade: false,
    });
    expect(open).not.toHaveBeenCalled();
    expect(refreshAccess).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith(['/admin/roles']);
  });

  it('should save once when asked twice, keeping the button focusable meanwhile', () => {
    const response = new Subject<IRole>();
    service.create.mockReturnValue(response);
    render();
    comp.editForm.controls.name.setValue('Clerk');
    const button = shown('roleSaveButton') as HTMLButtonElement;
    button.click();
    button.click();
    fixture.detectChanges();

    expect(service.create).toHaveBeenCalledOnce();
    // Un pulsante `disabled` perde il focus, e la conferma che si apre dopo non saprebbe a chi ridarlo.
    expect(button.disabled).toBe(false);
    expect(button.getAttribute('aria-disabled')).toBe('true');

    response.error(new HttpErrorResponse({ status: 500 }));
    fixture.detectChanges();
    expect(button.getAttribute('aria-disabled')).toBe('false');
    button.click();
    expect(service.create).toHaveBeenCalledTimes(2);
  });

  it('should show the name of the saved role as text in the alert, which is HTML', () => {
    service.create.mockReturnValue(of(aRole({ code: 'ROLE_C_9', name: '<b>Boss</b>' })));
    const addAlert = vi.spyOn(TestBed.inject(AlertService), 'addAlert');
    render();
    comp.editForm.controls.name.setValue('<b>Boss</b>');
    comp.save();

    expect(addAlert).toHaveBeenCalledWith(expect.objectContaining({ translationParams: { name: '&lt;b&gt;Boss&lt;/b&gt;' } }));
  });

  it('should say which text has characters that are not allowed', () => {
    service.create.mockReturnValue(
      throwError(
        () => new HttpErrorResponse({ status: 400, error: { message: 'error.validation', fieldErrors: [{ field: 'description' }] } }),
      ),
    );
    render();
    comp.editForm.patchValue({ name: 'Clerk', description: 'a\u200db' });
    comp.save();
    fixture.detectChanges();

    expect(shown('roleProblem')!.textContent).toContain('roles.invalidCharacters.description');
  });

  it('should not save without a name', () => {
    render();
    comp.editForm.controls.name.setValue('   ');
    const focus = vi.spyOn(page.querySelector<HTMLElement>('#field_name')!, 'focus');
    comp.save();
    fixture.detectChanges();

    expect(service.create).not.toHaveBeenCalled();
    expect(page.querySelector('#name-help')!.textContent).toContain('entity.validation.required');
    expect(focus).toHaveBeenCalled();
  });

  it('should select and clear a whole area, showing when it is partly selected', () => {
    render();
    const area = shown('selectArea') as HTMLInputElement;
    page.querySelector<HTMLInputElement>('[data-permission="invoices.read"]')!.click();
    fixture.detectChanges();
    expect(area.indeterminate).toBe(true);

    area.click();
    fixture.detectChanges();
    expect(checked()).toEqual(['invoices.read', 'invoices.write']);
    expect(area.indeterminate).toBe(false);

    area.click();
    fixture.detectChanges();
    expect(checked()).toEqual([]);
  });

  it('should say which permissions the new parent does not have, not send them, and find them again going back', () => {
    render({ parent: 'ROLE_ADMIN' });
    comp.editForm.controls.name.setValue('Clerk');
    comp.toggle('menus.edit', true);
    comp.toggle('invoices.read', true);
    chooseParent('ROLE_C_1');

    expect(shown('roleLostPermissions')).not.toBeNull();
    expect(comp.lost().map(({ code }) => code)).toEqual(['menus.edit']);
    comp.save();
    expect(service.create).toHaveBeenCalledWith(expect.objectContaining({ parentCode: 'ROLE_C_1', permissions: ['invoices.read'] }));

    chooseParent('ROLE_ADMIN');
    expect(shown('roleLostPermissions')).toBeNull();
    expect(checked()).toEqual(['invoices.read', 'menus.edit']);
  });

  describe('administrator role', () => {
    it('should hide the permissions and ask for a confirmation before saving', () => {
      render();
      comp.editForm.controls.name.setValue('Boss');
      chooseParent(null);

      expect(shown('roleAdministratorNote')).not.toBeNull();
      expect(offered()).toEqual([]);
      comp.save();
      expect(dialog.componentInstance.confirmation).toEqual({ kind: 'administrator' });
      expect(service.create).not.toHaveBeenCalled();
      dialog.closed.next(true);

      expect(service.create).toHaveBeenCalledWith(expect.objectContaining({ parentCode: null, confirmAdministrator: true }));
    });

    it('should not ask again for a role that is already an administrator', () => {
      service.query.mockReturnValue(of([...sampleRoles, aRole({ code: 'ROLE_C_9', administrator: true })]));
      render({ code: 'ROLE_C_9' });
      comp.save();

      expect(open).not.toHaveBeenCalled();
      expect(service.update).toHaveBeenCalledWith('ROLE_C_9', expect.objectContaining({ parentCode: null }));
    });
  });

  describe('existing role', () => {
    it('should send the version read and exclude the role and those below from the parents', () => {
      render({ code: 'ROLE_C_1' });

      expect(comp.parents().map(({ role }) => role.code)).toEqual(['ROLE_ADMIN']);
      expect(checked()).toEqual(['invoices.read', 'invoices.write']);
      comp.save();

      expect(service.update).toHaveBeenCalledWith('ROLE_C_1', expect.objectContaining({ version: 7, confirmCascade: false }));
    });

    it('should list the roles that lose a permission and save again only when confirmed', () => {
      service.update.mockImplementationOnce(refuse(409, 'error.roleCascadeNotConfirmed', { roles: ['Clerk'] }));
      render({ code: 'ROLE_C_1' });
      comp.toggle('invoices.read', false);
      comp.save();

      expect(dialog.componentInstance.confirmation).toEqual({ kind: 'cascade', roles: ['Clerk'] });
      expect(service.update).toHaveBeenCalledTimes(1);
      dialog.closed.next(true);

      expect(service.update).toHaveBeenLastCalledWith(
        'ROLE_C_1',
        expect.objectContaining({ confirmCascade: true, permissions: ['invoices.write'] }),
      );
      expect(navigate).toHaveBeenCalled();
    });

    it('should offer to reload after a conflict of versions, keeping the page until then', () => {
      service.update.mockImplementation(refuse(409, 'error.concurrencyFailure'));
      render({ code: 'ROLE_C_1' });
      comp.editForm.controls.name.setValue('Mine');
      comp.save();
      fixture.detectChanges();

      expect(shown('roleProblem')!.textContent).toContain('error.concurrencyFailure');
      expect(comp.editForm.controls.name.value).toBe('Mine');
      expect(comp.isSaving()).toBe(false);
      shown('roleReloadButton')!.click();
      fixture.detectChanges();

      expect(comp.editForm.controls.name.value).toBe('Manager');
      expect(shown('roleProblem')).toBeNull();
      expect(document.activeElement).toBe(shown('RoleUpdateHeading'));
    });

    it('should show a refusal that a reload would not solve without the button', () => {
      service.update.mockImplementation(refuse(409, 'error.roleNameExists'));
      render({ code: 'ROLE_C_1' });
      comp.save();
      fixture.detectChanges();

      expect(shown('roleProblem')!.textContent).toContain('error.roleNameExists');
      expect(shown('roleReloadButton')).toBeNull();
      expect(navigate).not.toHaveBeenCalled();
    });

    it('should warn about the permissions that no longer exist and about the users that have the role', () => {
      service.query.mockReturnValue(
        of([sampleRoles[0], aRole({ code: 'ROLE_C_9', parentCode: 'ROLE_ADMIN', unknownPermissions: ['old.one'], userCount: 2 })]),
      );
      render({ code: 'ROLE_C_9' });

      expect(shown('roleUnknownPermissions')!.textContent).toContain('roles.unknownPermissionsHelp');
      expect(comp.unknown()).toEqual(['old.one']);
      expect(shown('roleInUse')).not.toBeNull();
    });

    it('should warn when only a role below has permissions that no longer exist, and not for the ones elsewhere', () => {
      service.query.mockReturnValue(
        of([
          sampleRoles[0],
          aRole({ code: 'ROLE_C_8', parentCode: 'ROLE_ADMIN' }),
          aRole({ code: 'ROLE_C_9', parentCode: 'ROLE_C_8', unknownPermissions: ['old.below'] }),
          aRole({ code: 'ROLE_C_10', parentCode: 'ROLE_ADMIN', unknownPermissions: ['old.elsewhere'] }),
        ]),
      );
      render({ code: 'ROLE_C_8' });

      expect(comp.unknown()).toEqual(['old.below']);
      expect(shown('roleUnknownPermissions')).not.toBeNull();
    });

    it('should not warn about permissions that no longer exist for an administrator role, which leaves the ones below alone', () => {
      service.query.mockReturnValue(
        of([
          sampleRoles[0],
          aRole({ code: 'ROLE_C_8', administrator: true }),
          aRole({ code: 'ROLE_C_9', parentCode: 'ROLE_C_8', unknownPermissions: ['old.below'] }),
        ]),
      );
      render({ code: 'ROLE_C_8' });

      expect(comp.unknown()).toEqual([]);
      expect(shown('roleUnknownPermissions')).toBeNull();

      // Con un padre non è più amministratore: salvando, li perde anche il ruolo sotto.
      chooseParent('ROLE_ADMIN');
      expect(comp.unknown()).toEqual(['old.below']);
    });

    it('should ask for a letter or a number in the name', () => {
      render({ code: 'ROLE_C_1' });
      comp.editForm.controls.name.setValue('---');
      comp.save();
      fixture.detectChanges();

      expect(page.querySelector('#name-help')!.textContent).toContain('roles.nameInvalid');
      expect(service.update).not.toHaveBeenCalled();
    });

    it.each([
      ['ROLE_C_99', 'error.roleNotFound'],
      ['ROLE_ADMIN', 'error.roleSystem'],
    ])('should explain why %s cannot be edited', (code, key) => {
      render({ code });

      expect(shown('roleProblem')!.textContent).toContain(key);
      expect(page.querySelector('form')).toBeNull();
    });
  });

  it('should copy a role as a new one', () => {
    render({ copy: 'ROLE_C_2' });
    comp.save();

    expect(comp.editForm.controls.parentCode.value).toBe('ROLE_C_1');
    expect(service.update).not.toHaveBeenCalled();
    expect(service.create).toHaveBeenCalledWith(expect.objectContaining({ parentCode: 'ROLE_C_1', permissions: ['invoices.read'] }));
  });

  it('should explain an empty catalog', () => {
    service.permissions.mockReturnValue(of([]));
    render();

    expect(shown('roleNoCatalog')).not.toBeNull();
    expect(shown('roleParentWithoutPermissions')).toBeNull();
  });

  // B9c: il permesso della base si può scegliere anche in un'app che non ne ha di suoi.
  it('should offer the permission of the base when the app has none', () => {
    service.permissions.mockReturnValue(of([aPermission('users.manage')]));
    service.query.mockReturnValue(of([aRole({ code: 'ROLE_ADMIN', administrator: true, permissions: ['users.manage'] })]));
    render();

    expect(shown('roleNoCatalog')).not.toBeNull();
    expect(page.querySelector('[data-permission="users.manage"]')).not.toBeNull();
  });

  it('should explain a parent without permissions', () => {
    service.query.mockReturnValue(of([...sampleRoles, aRole({ code: 'ROLE_C_9', parentCode: 'ROLE_ADMIN' })]));
    render({ parent: 'ROLE_C_9' });

    expect(shown('roleParentWithoutPermissions')).not.toBeNull();
  });
});
