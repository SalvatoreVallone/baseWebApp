import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { fas } from '@fortawesome/free-solid-svg-icons';
import { NgbConfig } from '@ng-bootstrap/ng-bootstrap/config';
import { NgbModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { TranslateService, provideTranslateService } from '@ngx-translate/core';

import texts from '../../../../i18n/en/roles.json';

import { RoleConfirmDialog, RoleConfirmation, confirmRoleChange } from './role-confirm-dialog';

describe('RoleConfirmDialog (B9b)', () => {
  let modalService: NgbModal;
  const confirmed = vi.fn();

  beforeEach(() => {
    confirmed.mockReset();
    TestBed.configureTestingModule({ providers: [provideTranslateService({ lang: 'en' })] });
    TestBed.inject(TranslateService).setTranslation('en', texts);
    TestBed.inject(FaIconLibrary).addIconPacks(fas);
    TestBed.inject(NgbConfig).animation = false;
    modalService = TestBed.inject(NgbModal);
  });

  afterEach(() => {
    modalService.dismissAll();
    TestBed.tick();
  });

  function open(confirmation: RoleConfirmation): HTMLElement {
    confirmRoleChange(modalService, confirmation).subscribe(confirmed);
    TestBed.tick();
    return document.querySelector<HTMLElement>('ngb-modal-window')!;
  }

  const click = (dialog: HTMLElement, name: string): void => dialog.querySelector<HTMLElement>(`[data-cy="${name}"]`)!.click();

  it('should explain an administrator role and emit only when confirmed', () => {
    const dialog = open({ kind: 'administrator' });

    expect(dialog.textContent).toContain('This role can do everything');
    expect(confirmed).not.toHaveBeenCalled();
    click(dialog, 'roleConfirmButton');

    expect(confirmed).toHaveBeenCalledOnce();
  });

  it('should emit once when the button is clicked twice while the dialog is closing', async () => {
    // Senza animazione la finestra sparisce al primo clic: il secondo non arriverebbe.
    TestBed.inject(NgbConfig).animation = true;
    let componentInstance!: RoleConfirmDialog;
    const { open: realOpen } = modalService;
    vi.spyOn(modalService, 'open').mockImplementation((...args) => {
      const modalRef = realOpen.apply(modalService, args);
      componentInstance = modalRef.componentInstance as RoleConfirmDialog;
      return modalRef;
    });
    open({ kind: 'administrator' });

    componentInstance.confirm();
    componentInstance.confirm();
    await vi.waitFor(() => expect(document.querySelector('ngb-modal-window')).toBeNull());

    expect(confirmed).toHaveBeenCalledOnce();
  });

  it('should emit nothing when cancelled', () => {
    click(open({ kind: 'administrator' }), 'roleConfirmCancel');

    expect(confirmed).not.toHaveBeenCalled();
  });

  it('should list the roles that would lose a permission, as text', () => {
    const dialog = open({ kind: 'cascade', roles: ['Clerk', '<b>Waiter</b>'] });

    expect(dialog.textContent).toContain('These roles will lose the permission too: Clerk, <b>Waiter</b>');
    expect(dialog.querySelector('b')).toBeNull();
  });

  it.each([
    [0, 'No user has this role.'],
    [1, 'One user has this role.'],
    [3, '3 users have this role.'],
  ])('should say how many users have a role to delete (%i)', (users, text) => {
    const dialog = open({ kind: 'delete', name: 'Clerk', users });

    expect(dialog.textContent).toContain('Clerk');
    expect(dialog.textContent).toContain(text);
  });

  it('should only explain why a role with others below cannot be deleted', () => {
    const dialog = open({ kind: 'hasChildren', name: 'Manager', roles: ['Clerk'] });

    expect(dialog.textContent).toContain('There are other roles below Manager: Clerk.');
    expect(dialog.querySelector('[data-cy="roleConfirmButton"]')).toBeNull();
    click(dialog, 'roleConfirmClose');

    expect(confirmed).not.toHaveBeenCalled();
  });
});
