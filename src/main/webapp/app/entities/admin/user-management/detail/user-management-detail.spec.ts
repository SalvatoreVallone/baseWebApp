import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { faArrowLeft, faPencilAlt } from '@fortawesome/free-solid-svg-icons';
import { provideTranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';

import { RoleService } from 'app/admin/roles/role.service';
import { sampleRoles } from 'app/admin/roles/role.test-samples';

import { UserManagementDetail } from './user-management-detail';

describe('UserManagement Management Detail Component', () => {
  let comp: UserManagementDetail;
  let fixture: ComponentFixture<UserManagementDetail>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        { provide: RoleService, useValue: { query: () => of(sampleRoles) } },
        provideRouter(
          [
            {
              path: '**',
              loadComponent: () => import('./user-management-detail').then(m => m.UserManagementDetail),
              resolve: { userManagement: () => of({ login: 'Ozella.Kertzmann' }) },
            },
          ],
          withComponentInputBinding(),
        ),
      ],
    });
    const library = TestBed.inject(FaIconLibrary);
    library.addIcons(faArrowLeft);
    library.addIcons(faPencilAlt);
  });

  beforeEach(() => {
    fixture = TestBed.createComponent(UserManagementDetail);
    comp = fixture.componentInstance;
  });

  describe('OnInit', () => {
    it('should load userManagement on init', async () => {
      const harness = await RouterTestingHarness.create();
      const instance = await harness.navigateByUrl('/', UserManagementDetail);

      // THEN
      expect(instance.userManagement()).toEqual(expect.objectContaining({ login: 'Ozella.Kertzmann' }));
    });
  });

  it('should show the names of the roles (B9b)', () => {
    fixture.componentRef.setInput('userManagement', { login: 'john', authorities: ['ROLE_C_1', 'ROLE_OLD'] });
    fixture.detectChanges();

    const badges = Array.from<HTMLElement>(fixture.nativeElement.querySelectorAll('jhi-role-badges .badge'));
    expect(badges.map(badge => badge.textContent.trim())).toEqual(['Manager', 'ROLE_OLD']);
  });

  describe('PreviousState', () => {
    it('should navigate to previous state', () => {
      vi.spyOn(globalThis.history, 'back');
      comp.previousState();
      expect(globalThis.history.back).toHaveBeenCalled();
    });
  });
});
