import { type Mock, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { fas } from '@fortawesome/free-solid-svg-icons';
import { provideTranslateService } from '@ngx-translate/core';
import { Subject, of, throwError } from 'rxjs';

import { ManagedUserService } from '../managed-user.service';
import { aManagedUser, sampleAssignableRoles } from '../managed-user.test-samples';

import ManagedUserRoles from './managed-user-roles';

describe('Managed user roles page (B9c)', () => {
  let fixture: ComponentFixture<ManagedUserRoles>;
  let page: HTMLElement;
  let service: { find: Mock; assignableRoles: Mock; replaceRoles: Mock };
  let navigate: Mock;

  beforeEach(() => {
    service = {
      find: vi.fn(() => of(aManagedUser({ login: 'ann' }))),
      assignableRoles: vi.fn(() => of(sampleAssignableRoles)),
      replaceRoles: vi.fn(() => of(aManagedUser({ login: 'ann' }))),
    };
    TestBed.configureTestingModule({
      providers: [provideTranslateService(), provideRouter([]), { provide: ManagedUserService, useValue: service }],
    });
    TestBed.inject(FaIconLibrary).addIconPacks(fas);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true) as Mock;
  });

  function render(login?: string): void {
    fixture = TestBed.createComponent(ManagedUserRoles);
    fixture.componentRef.setInput('login', login);
    fixture.detectChanges();
    page = fixture.nativeElement;
    document.body.append(page);
  }

  const boxes = (): HTMLInputElement[] => Array.from(page.querySelectorAll<HTMLInputElement>('[data-cy="userRole"]'));
  const click = (selector: string): void => {
    page.querySelector<HTMLElement>(selector)!.click();
    fixture.detectChanges();
  };

  it('should offer only the assignable roles, in the order of the tree', () => {
    render('ann');

    expect(boxes().map(({ dataset, checked }) => [dataset.role, checked])).toEqual([
      ['ROLE_C_2', false],
      ['ROLE_C_3', true],
    ]);
    expect(page.querySelector('input[type="text"], input[type="email"]')).toBeNull();
  });

  it('should send all the chosen roles', () => {
    render('ann');
    click('[data-role="ROLE_C_2"]');
    click('[data-cy="managedUserSave"]');

    expect(service.replaceRoles).toHaveBeenCalledWith('ann', ['ROLE_C_3', 'ROLE_C_2']);
    expect(navigate).toHaveBeenCalledWith(['/managed-users']);
  });

  it('should ask for at least one role', () => {
    render('ann');
    click('[data-role="ROLE_C_3"]');
    click('[data-cy="managedUserSave"]');

    expect(page.querySelector('[data-cy="managedUserRolesRequired"]')).not.toBeNull();
    expect(service.replaceRoles).not.toHaveBeenCalled();
  });

  it('should stay on the page and explain a refused change', () => {
    service.replaceRoles.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 403, error: { message: 'error.rolesNotTogether' } })),
    );
    render('ann');
    click('[data-cy="managedUserSave"]');

    expect(page.querySelector('[data-cy="managedUserProblem"]')!.textContent).toContain('error.rolesNotTogether');
    expect(fixture.componentInstance.isSaving()).toBe(false);
    expect(navigate).not.toHaveBeenCalled();
  });

  it('should show no form for a user that cannot be managed', () => {
    service.find.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    render('ann');

    expect(page.querySelector('form')).toBeNull();
    expect(page.querySelector('[data-cy="managedUserProblem"]')!.textContent).toContain('managedUsers.notFound');
  });

  it('should not ask for a user without a login in the address', () => {
    render();

    expect(service.find).not.toHaveBeenCalled();
    expect(page.querySelector('[data-cy="managedUserProblem"]')).not.toBeNull();
  });

  it('should save once when asked twice, keeping the button focusable meanwhile', () => {
    service.replaceRoles.mockReturnValue(new Subject());
    render('ann');
    const button = page.querySelector<HTMLButtonElement>('[data-cy="managedUserSave"]')!;
    button.click();
    button.click();
    fixture.detectChanges();

    expect(service.replaceRoles).toHaveBeenCalledOnce();
    expect(button.disabled).toBe(false);
    expect(button.getAttribute('aria-disabled')).toBe('true');
  });
});
