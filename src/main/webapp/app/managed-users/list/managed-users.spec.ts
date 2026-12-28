import { type Mock, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpErrorResponse, HttpHeaders, HttpResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { fas } from '@fortawesome/free-solid-svg-icons';
import { NgbModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { provideTranslateService } from '@ngx-translate/core';
import { BehaviorSubject, Subject, of, throwError } from 'rxjs';

import { AlertService } from 'app/core/util';
import { IManagedUser } from '../managed-user.model';
import { ManagedUserService } from '../managed-user.service';
import { aManagedUser, sampleAssignableRoles } from '../managed-user.test-samples';

import ManagedUsers from './managed-users';

describe('Managed users page (B9c)', () => {
  let fixture: ComponentFixture<ManagedUsers>;
  let service: { query: Mock; assignableRoles: Mock; deactivate: Mock };
  let queryParamMap: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  let closed: Subject<boolean>;
  let open: Mock;

  const pageOf = (users: IManagedUser[], total = users.length): HttpResponse<IManagedUser[]> =>
    new HttpResponse({ body: users, headers: new HttpHeaders({ 'X-Total-Count': String(total) }) });

  beforeEach(() => {
    service = {
      query: vi.fn(() => of(pageOf([aManagedUser({ login: 'ann' }), aManagedUser({ login: 'bob', activated: false })]))),
      assignableRoles: vi.fn(() => of(sampleAssignableRoles)),
      deactivate: vi.fn(() => of(null)),
    };
    queryParamMap = new BehaviorSubject(convertToParamMap({}));
    closed = new Subject();
    open = vi.fn(() => ({ componentInstance: {}, closed }));
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideRouter([]),
        { provide: ManagedUserService, useValue: service },
        { provide: ActivatedRoute, useValue: { queryParamMap } },
        { provide: NgbModal, useValue: { open } },
      ],
    });
    TestBed.inject(FaIconLibrary).addIconPacks(fas);
  });

  function render(): HTMLElement {
    fixture = TestBed.createComponent(ManagedUsers);
    fixture.detectChanges();
    document.body.append(fixture.nativeElement);
    return fixture.nativeElement as HTMLElement;
  }

  const row = (page: HTMLElement, login: string): HTMLElement => page.querySelector<HTMLElement>(`[data-login="${login}"]`)!;
  const shown = (element: HTMLElement, name: string): HTMLElement | null => element.querySelector<HTMLElement>(`[data-cy="${name}"]`);

  it('should show the users with the names of their roles', () => {
    const page = render();

    expect(row(page, 'ann').textContent).toContain('Waiter');
    expect(shown(row(page, 'ann'), 'managedUserDeactivated')).toBeNull();
    expect(shown(row(page, 'ann'), 'managedUserRolesButton')!.getAttribute('href')).toBe('/managed-users/roles?login=ann');
  });

  it('should not offer to change the state of a deactivated user', () => {
    const page = render();

    expect(shown(row(page, 'bob'), 'managedUserDeactivated')).not.toBeNull();
    expect(shown(row(page, 'bob'), 'managedUserDeactivateButton')).toBeNull();
  });

  it('should show a name written by a user as text', () => {
    service.query.mockReturnValue(of(pageOf([aManagedUser({ login: 'eve', firstName: '<img src=x>' })])));
    const page = render();

    expect(row(page, 'eve').textContent).toContain('<img src=x>');
    expect(page.querySelector('img')).toBeNull();
  });

  it('should ask for the page and the order in the address', () => {
    render();
    expect(service.query).toHaveBeenLastCalledWith({ page: 0, size: 20, sort: ['login,asc'] });

    queryParamMap.next(convertToParamMap({ page: '3', sort: 'email,desc' }));
    expect(service.query).toHaveBeenLastCalledWith({ page: 2, size: 20, sort: ['email,desc'] });

    queryParamMap.next(convertToParamMap({ page: 'x' }));
    expect(service.query).toHaveBeenLastCalledWith({ page: 0, size: 20, sort: ['login,asc'] });
  });

  it('should ignore the answer of a page left behind', () => {
    const late = new Subject<HttpResponse<IManagedUser[]>>();
    service.query.mockReturnValueOnce(late);
    const page = render();
    queryParamMap.next(convertToParamMap({ page: '2' }));
    late.next(pageOf([aManagedUser({ login: 'late' })]));
    fixture.detectChanges();

    expect(row(page, 'late')).toBeNull();
    expect(row(page, 'ann')).not.toBeNull();
  });

  it('should deactivate a user only after the confirmation', () => {
    const addAlert = vi.spyOn(TestBed.inject(AlertService), 'addAlert');
    const page = render();
    shown(row(page, 'ann'), 'managedUserDeactivateButton')!.click();
    expect(open).toHaveBeenCalled();
    expect(service.deactivate).not.toHaveBeenCalled();

    closed.next(true);
    closed.next(true);

    expect(service.deactivate).toHaveBeenCalledExactlyOnceWith('ann');
    expect(document.activeElement).toBe(shown(page, 'managedUsersHeading'));
    expect(service.query).toHaveBeenCalledTimes(2);
    expect(addAlert).toHaveBeenCalledWith(expect.objectContaining({ translationKey: 'managedUsers.deactivated' }));
  });

  it('should say why a user could not be deactivated and refresh the list', () => {
    service.deactivate.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    const page = render();
    shown(row(page, 'ann'), 'managedUserDeactivateButton')!.click();
    closed.next(true);
    fixture.detectChanges();

    expect(shown(page, 'managedUsersProblem')!.textContent).toContain('managedUsers.notFound');
    expect(service.query).toHaveBeenCalledTimes(2);
  });

  it('should explain that nobody can be managed without roles below', () => {
    service.query.mockReturnValue(of(pageOf([])));
    service.assignableRoles.mockReturnValue(of([]));
    const page = render();

    expect(shown(page, 'managedUsersNoRoles')).not.toBeNull();
    expect(shown(page, 'managedUsersEmpty')).toBeNull();
    expect(shown(page, 'managedUserCreate')).toBeNull();
  });

  it('should say when there are no users yet', () => {
    service.query.mockReturnValue(of(pageOf([])));
    const page = render();

    expect(shown(page, 'managedUsersEmpty')).not.toBeNull();
    expect(shown(page, 'managedUserCreate')).not.toBeNull();
  });

  it('should show an error of the list and recover', () => {
    service.query.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 503 })));
    const page = render();
    expect(shown(page, 'managedUsersProblem')!.textContent).toContain('error.http.503');
    expect(shown(page, 'managedUsersEmpty')).toBeNull();

    shown(page, 'managedUsersRefresh')!.click();
    fixture.detectChanges();

    expect(shown(page, 'managedUsersProblem')).toBeNull();
    expect(row(page, 'ann')).not.toBeNull();
  });

  it('should show the codes of the roles when their names cannot be read', () => {
    service.assignableRoles.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 500 })));

    expect(row(render(), 'ann').textContent).toContain('ROLE_C_3');
  });

  it('should keep the order when the page changes', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    render();
    fixture.componentInstance.navigate(2, { predicate: 'email', order: 'desc' });

    expect(navigate).toHaveBeenCalledWith(['./'], expect.objectContaining({ queryParams: { page: 2, sort: ['email,desc'] } }));
  });

  it('should leave no users and no buttons when the permission is gone', () => {
    const page = render();
    service.query.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 403 })));
    shown(page, 'managedUsersRefresh')!.click();
    fixture.detectChanges();

    expect(shown(page, 'managedUsersProblem')!.textContent).toContain('error.http.403');
    expect(shown(page, 'managedUserRow')).toBeNull();
    expect(shown(page, 'managedUserCreate')).toBeNull();
  });
});
