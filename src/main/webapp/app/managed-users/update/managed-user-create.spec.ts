import { type Mock, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { fas } from '@fortawesome/free-solid-svg-icons';
import { TranslateService, provideTranslateService } from '@ngx-translate/core';
import { Subject, of, throwError } from 'rxjs';

import { AssignableRole } from '../managed-user.model';
import { ManagedUserService } from '../managed-user.service';
import { aManagedUser, sampleAssignableRoles } from '../managed-user.test-samples';

import ManagedUserCreate from './managed-user-create';

describe('Managed user creation page (B9c)', () => {
  let fixture: ComponentFixture<ManagedUserCreate>;
  let page: HTMLElement;
  let service: { assignableRoles: Mock; create: Mock };
  let navigate: Mock;

  beforeEach(() => {
    service = {
      assignableRoles: vi.fn(() => of(sampleAssignableRoles)),
      create: vi.fn(() => of(aManagedUser({ login: 'ann' }))),
    };
    TestBed.configureTestingModule({
      providers: [provideTranslateService(), provideRouter([]), { provide: ManagedUserService, useValue: service }],
    });
    TestBed.inject(FaIconLibrary).addIconPacks(fas);
    vi.spyOn(TestBed.inject(TranslateService), 'getCurrentLang').mockReturnValue('it');
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true) as Mock;
    fixture = TestBed.createComponent(ManagedUserCreate);
    fixture.detectChanges();
    page = fixture.nativeElement;
    document.body.append(page);
  });

  function fill(): void {
    fixture.componentInstance.editForm.patchValue({ login: 'ann', email: 'ann@example.org', firstName: ' Ann ' });
  }

  const click = (selector: string): void => {
    page.querySelector<HTMLElement>(selector)!.click();
    fixture.detectChanges();
  };

  it('should create a user in the language of the page', () => {
    fill();
    click('[data-role="ROLE_C_3"]');
    click('[data-cy="managedUserSave"]');

    expect(service.create).toHaveBeenCalledWith({
      login: 'ann',
      firstName: 'Ann',
      lastName: null,
      email: 'ann@example.org',
      langKey: 'it',
      roles: ['ROLE_C_3'],
    });
    expect(navigate).toHaveBeenCalledWith(['/managed-users']);
  });

  function renderAgain(): void {
    page.remove();
    fixture = TestBed.createComponent(ManagedUserCreate);
    fixture.detectChanges();
    page = fixture.nativeElement;
  }

  it('should explain that there are no roles to give instead of showing a form that cannot be saved', () => {
    service.assignableRoles.mockReturnValue(of([]));
    renderAgain();

    expect(page.querySelector('[data-cy="managedUserNoRoles"]')!.textContent).toContain('managedUsers.noRoles');
    expect(page.querySelector('form')).toBeNull();
    expect(page.querySelector('[data-cy="managedUserBack"]')).not.toBeNull();
  });

  it('should show why the roles cannot be read, and nothing before knowing them', () => {
    const roles = new Subject<AssignableRole[]>();
    service.assignableRoles.mockReturnValue(roles);
    renderAgain();
    expect(page.querySelector('form, [data-cy="managedUserNoRoles"]')).toBeNull();

    roles.error(new HttpErrorResponse({ status: 503 }));
    fixture.detectChanges();

    expect(page.querySelector('[data-cy="managedUserProblem"]')).not.toBeNull();
    expect(page.querySelector('form, [data-cy="managedUserNoRoles"]')).toBeNull();
  });

  it('should not send a user without roles', () => {
    fill();
    click('[data-cy="managedUserSave"]');

    expect(page.querySelector('[data-cy="managedUserRolesRequired"]')).not.toBeNull();
    expect(document.activeElement).toBe(page.querySelector('[data-cy="userRole"]'));
    expect(service.create).not.toHaveBeenCalled();
  });

  it('should point out the wrong fields', () => {
    fixture.componentInstance.editForm.patchValue({ login: 'a b', email: 'nope', lastName: 'x'.repeat(51) });
    click('[data-role="ROLE_C_3"]');
    click('[data-cy="managedUserSave"]');

    expect(document.activeElement).toBe(page.querySelector('#field_login'));
    expect(page.querySelector('#error_login')!.textContent).toContain('patternLogin');
    expect(page.querySelector('#error_email')!.textContent).toContain('email.invalid');
    expect(page.querySelector('#error_lastName small')).not.toBeNull();
    expect(page.querySelector('#error_firstName small')).toBeNull();
    expect(service.create).not.toHaveBeenCalled();
  });

  it('should keep the data when the login is already used', () => {
    service.create.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 400, error: { message: 'error.userexists' } })));
    fill();
    click('[data-role="ROLE_C_3"]');
    click('[data-cy="managedUserSave"]');

    expect(page.querySelector('[data-cy="managedUserProblem"]')!.textContent).toContain('error.userexists');
    expect(fixture.componentInstance.editForm.controls.login.value).toBe('ann');
    expect(navigate).not.toHaveBeenCalled();
  });

  it('should save once when asked twice, keeping the button focusable meanwhile', () => {
    service.create.mockReturnValue(new Subject());
    fill();
    click('[data-role="ROLE_C_3"]');
    const button = page.querySelector<HTMLButtonElement>('[data-cy="managedUserSave"]')!;
    button.click();
    button.click();
    fixture.detectChanges();

    expect(service.create).toHaveBeenCalledOnce();
    expect(button.disabled).toBe(false);
    expect(button.getAttribute('aria-disabled')).toBe('true');
  });
});
