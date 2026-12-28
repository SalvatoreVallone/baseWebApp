import { type Mock, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { fas } from '@fortawesome/free-solid-svg-icons';
import { NgbModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { TranslateService, provideTranslateService } from '@ngx-translate/core';
import { Subject, of, throwError } from 'rxjs';

import { AccountService } from 'app/core/auth';
import { AlertService } from 'app/core/util';
import { RoleConfirmation } from '../confirm/role-confirm-dialog';
import { aPermission, aRole, sampleCatalog, sampleRoles } from '../role.test-samples';
import { RoleService } from '../role.service';

import Roles from './roles';

describe('Roles page (B9b)', () => {
  let fixture: ComponentFixture<Roles>;
  let service: { query: Mock; permissions: Mock; delete: Mock };
  let refreshAccess: Mock;
  let open: Mock;
  let dialogs: { confirmation?: RoleConfirmation; closed: Subject<boolean> }[];

  beforeEach(() => {
    service = {
      query: vi.fn(() => of(sampleRoles)),
      permissions: vi.fn(() => of(sampleCatalog)),
      delete: vi.fn(() => of(undefined)),
    };
    refreshAccess = vi.fn();
    dialogs = [];
    open = vi.fn(() => {
      const componentInstance: { confirmation?: RoleConfirmation } = {};
      const closed = new Subject<boolean>();
      dialogs.push({
        get confirmation() {
          return componentInstance.confirmation;
        },
        closed,
      });
      return { componentInstance, closed };
    });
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
  });

  function render(): HTMLElement {
    fixture = TestBed.createComponent(Roles);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  const row = (page: HTMLElement, code: string): HTMLElement => page.querySelector<HTMLElement>(`[data-role="${code}"]`)!;
  const has = (element: HTMLElement, name: string): boolean => element.querySelector(`[data-cy="${name}"]`) !== null;
  const remove = (page: HTMLElement, code: string): void =>
    row(page, code).querySelector<HTMLElement>('[data-cy="roleDeleteButton"]')!.click();

  it('should nest the roles below their parent and keep ROLE_USER outside', () => {
    const page = render();

    expect(row(page, 'ROLE_C_2').closest('ul')!.closest('li')!.contains(row(page, 'ROLE_C_1'))).toBe(true);
    expect(row(page, 'ROLE_USER').closest('ul')).toBeNull();
    expect(page.querySelectorAll('[data-cy="roleRow"]')).toHaveLength(4);
  });

  it('should not offer to change the built-in roles', () => {
    const page = render();

    for (const code of ['ROLE_ADMIN', 'ROLE_USER']) {
      expect(has(row(page, code), 'roleEditButton')).toBe(false);
      expect(has(row(page, code), 'roleDeleteButton')).toBe(false);
      expect(has(row(page, code), 'roleDuplicateButton')).toBe(false);
    }
    expect(has(row(page, 'ROLE_ADMIN'), 'roleAddBelowButton')).toBe(true);
    expect(has(row(page, 'ROLE_USER'), 'roleAddBelowButton')).toBe(false);
    expect(has(row(page, 'ROLE_C_1'), 'roleEditButton')).toBe(true);
  });

  it('should show a name written by a user as text', () => {
    service.query.mockReturnValue(of([aRole({ code: 'ROLE_C_9', administrator: true, name: '<img src=x>', description: '<b>x</b>' })]));

    const page = render();

    expect(row(page, 'ROLE_C_9').textContent).toContain('<img src=x>');
    expect(page.querySelector('img, b')).toBeNull();
  });

  it.each([[[]], [[aPermission('users.manage')]]])('should explain a catalog without permissions of the app (%#)', catalog => {
    service.permissions.mockReturnValue(of(catalog));

    expect(has(render(), 'rolesNoCatalog')).toBe(true);
  });

  it('should not talk about an empty catalog when there are permissions', () => {
    expect(has(render(), 'rolesNoCatalog')).toBe(false);
  });

  it('should point out the permissions that no longer exist', () => {
    service.query.mockReturnValue(of([aRole({ code: 'ROLE_C_9', administrator: true, unknownPermissions: ['old.one'] })]));

    expect(has(render(), 'roleUnknown')).toBe(true);
  });

  it('should show the label of a permission, or its code when the app has no text for it', () => {
    render();
    TestBed.inject(TranslateService).setTranslation('en', { permission: { invoices: { read: { label: 'See the invoices' } } } });
    TestBed.inject(TranslateService).use('en');

    expect(fixture.componentInstance.permissionLabel('invoices.read')).toBe('See the invoices');
    expect(fixture.componentInstance.permissionLabel('gone.one')).toBe('gone.one');
  });

  it('should show why the roles cannot be read', () => {
    service.query.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 0 })));

    const page = render();

    expect(page.querySelector('[data-cy="rolesProblem"]')!.textContent).toContain('error.server.not.reachable');
    expect(fixture.componentInstance.isLoading()).toBe(false);
  });

  describe('delete', () => {
    it('should explain why a role with others below cannot be deleted, without calling the server', () => {
      remove(render(), 'ROLE_C_1');

      expect(dialogs[0].confirmation).toEqual({ kind: 'hasChildren', name: 'Manager', roles: ['Clerk'] });
      expect(service.delete).not.toHaveBeenCalled();
    });

    it('should delete an assigned role only after confirming the number of users', () => {
      remove(render(), 'ROLE_C_2');

      expect(dialogs[0].confirmation).toEqual({ kind: 'delete', name: 'Clerk', users: 3 });
      expect(service.delete).not.toHaveBeenCalled();
      dialogs[0].closed.next(true);

      expect(service.delete).toHaveBeenCalledWith('ROLE_C_2', true);
      expect(refreshAccess).toHaveBeenCalled();
      expect(service.query).toHaveBeenCalledTimes(2);
    });

    it('should not confirm the removal from users it has not shown, and ask again with the right number', () => {
      service.query.mockReturnValue(of([sampleRoles[0], aRole({ code: 'ROLE_C_9', name: 'New', parentCode: 'ROLE_ADMIN' })]));
      service.delete.mockReturnValueOnce(
        throwError(() => new HttpErrorResponse({ status: 409, error: { message: 'error.roleAssigned', params: { count: 2 } } })),
      );
      remove(render(), 'ROLE_C_9');
      dialogs[0].closed.next(true);

      expect(service.delete).toHaveBeenLastCalledWith('ROLE_C_9', false);
      expect(dialogs[1].confirmation).toEqual({ kind: 'delete', name: 'New', users: 2 });
      dialogs[1].closed.next(true);

      expect(service.delete).toHaveBeenLastCalledWith('ROLE_C_9', true);
    });

    it('should show the refusal and reload the list', () => {
      service.delete.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409, error: { message: 'error.lastAdmin' } })));
      const page = render();
      remove(page, 'ROLE_C_2');
      dialogs[0].closed.next(true);
      fixture.detectChanges();

      expect(page.querySelector('[data-cy="rolesProblem"]')!.textContent).toContain('error.lastAdmin');
      expect(service.query).toHaveBeenCalledTimes(2);
    });

    it('should not let a name become HTML in the confirmation of the deletion', () => {
      service.query.mockReturnValue(of([aRole({ code: 'ROLE_C_9', name: '<b>x</b>', administrator: true })]));
      const addAlert = vi.spyOn(TestBed.inject(AlertService), 'addAlert');
      remove(render(), 'ROLE_C_9');
      dialogs[0].closed.next(true);

      expect(addAlert).toHaveBeenCalledWith(expect.objectContaining({ translationParams: { name: '&lt;b&gt;x&lt;/b&gt;' } }));
    });
  });
});
