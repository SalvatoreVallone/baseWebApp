import { beforeEach, describe, expect, it, vi } from 'vitest';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { fas } from '@fortawesome/free-solid-svg-icons';
import { provideTranslateService } from '@ngx-translate/core';
import { Subject, from, of, throwError } from 'rxjs';

import { RoleService } from 'app/admin/roles/role.service';
import { sampleRoles } from 'app/admin/roles/role.test-samples';
import { UserManagementService } from '../service/user-management.service';
import { IUserManagement } from '../user-management.model';

import { UserManagementFormService } from './user-management-form.service';
import { UserManagementUpdate } from './user-management-update';

describe('UserManagement Management Update Component', () => {
  let comp: UserManagementUpdate;
  let fixture: ComponentFixture<UserManagementUpdate>;
  let activatedRoute: ActivatedRoute;
  let userManagementFormService: UserManagementFormService;
  let userManagementService: UserManagementService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: {
            params: from([{}]),
          },
        },
      ],
    });

    fixture = TestBed.createComponent(UserManagementUpdate);
    activatedRoute = TestBed.inject(ActivatedRoute);
    userManagementFormService = TestBed.inject(UserManagementFormService);
    userManagementService = TestBed.inject(UserManagementService);

    comp = fixture.componentInstance;
  });

  describe('ngOnInit', () => {
    it('should update editForm', () => {
      const userManagement: IUserManagement = { login: 'Anya.Schiller33' };

      activatedRoute.data = of({ userManagement });
      comp.ngOnInit();

      expect(comp.userManagement).toEqual(userManagement);
    });
  });

  describe('save', () => {
    it('should call update service on save for existing entity', () => {
      // GIVEN
      const saveSubject = new Subject<IUserManagement>();
      const userManagement = { login: 'Ozella.Kertzmann' };
      vi.spyOn(userManagementFormService, 'getUserManagement').mockReturnValue(userManagement);
      vi.spyOn(userManagementService, 'update').mockReturnValue(saveSubject);
      vi.spyOn(comp, 'previousState');
      activatedRoute.data = of({ userManagement });
      comp.ngOnInit();

      // WHEN
      comp.save();
      expect(comp.isSaving()).toEqual(true);
      saveSubject.next(userManagement);
      saveSubject.complete();

      // THEN
      expect(userManagementFormService.getUserManagement).toHaveBeenCalled();
      expect(comp.previousState).toHaveBeenCalled();
      expect(userManagementService.update).toHaveBeenCalledWith(expect.objectContaining(userManagement));
      expect(comp.isSaving()).toEqual(false);
    });

    it('should call create service on save for new entity', () => {
      // GIVEN
      const saveSubject = new Subject<IUserManagement>();
      const userManagement = { login: 'Ozella.Kertzmann' };
      vi.spyOn(userManagementFormService, 'getUserManagement').mockReturnValue({ id: null, login: null });
      vi.spyOn(userManagementService, 'create').mockReturnValue(saveSubject);
      vi.spyOn(comp, 'previousState');
      activatedRoute.data = of({ userManagement: null });
      comp.ngOnInit();

      // WHEN
      comp.save();
      expect(comp.isSaving()).toEqual(true);
      saveSubject.next(userManagement);
      saveSubject.complete();

      // THEN
      expect(userManagementFormService.getUserManagement).toHaveBeenCalled();
      expect(userManagementService.create).toHaveBeenCalled();
      expect(comp.isSaving()).toEqual(false);
      expect(comp.previousState).toHaveBeenCalled();
    });

    it('should set isSaving to false on error', () => {
      // GIVEN
      const saveSubject = new Subject<IUserManagement>();
      const userManagement = { id: 123, login: 'Ozella.Kertzmann' };
      vi.spyOn(userManagementService, 'update').mockReturnValue(saveSubject);
      vi.spyOn(comp, 'previousState');
      activatedRoute.data = of({ userManagement });
      comp.ngOnInit();

      // WHEN
      comp.save();
      expect(comp.isSaving()).toEqual(true);
      saveSubject.error('This is an error!');

      // THEN
      expect(userManagementService.update).toHaveBeenCalled();
      expect(comp.isSaving()).toEqual(false);
      expect(comp.previousState).not.toHaveBeenCalled();
    });
  });

  describe('roles (B9b)', () => {
    const boxes = (): HTMLInputElement[] => Array.from<HTMLInputElement>(fixture.nativeElement.querySelectorAll('[data-cy="userRole"]'));
    const checkedRoles = (): (string | undefined)[] =>
      boxes()
        .filter(({ checked }) => checked)
        .map(({ dataset }) => dataset.role);

    function edit(authorities: string[]): void {
      TestBed.inject(FaIconLibrary).addIconPacks(fas);
      activatedRoute.data = of({ userManagement: { id: 1, login: 'john', email: 'john@example.org', authorities } });
      fixture.detectChanges();
    }

    function mockRoles(): void {
      const roleService = TestBed.inject(RoleService);
      vi.spyOn(roleService, 'query').mockReturnValue(of(sampleRoles));
      vi.spyOn(roleService, 'assignableCodes').mockReturnValue(of([...sampleRoles.map(({ code }) => code), 'ROLE_UNUSED']));
    }

    it('should offer the roles in the order of the tree, then the authorities that are not roles', () => {
      mockRoles();
      edit(['ROLE_C_1', 'ROLE_OLD']);

      expect(boxes().map(({ dataset }) => dataset.role)).toEqual([
        'ROLE_USER',
        'ROLE_ADMIN',
        'ROLE_C_1',
        'ROLE_C_2',
        'ROLE_UNUSED',
        'ROLE_OLD',
      ]);
      expect(checkedRoles()).toEqual(['ROLE_C_1', 'ROLE_OLD']);
    });

    it('should link each box to its texts also for an old authority with spaces', () => {
      mockRoles();
      edit(['Old role']);
      const box = boxes().find(({ dataset }) => dataset.role === 'Old role')!;
      const page = fixture.nativeElement as HTMLElement;

      // `aria-describedby` è un elenco di id separati da spazi.
      expect(box.id).not.toMatch(/\s/);
      expect(box.labels?.[0].textContent).toContain('Old role');
      const described = box.getAttribute('aria-describedby')!.split(' ');
      expect(described.map(id => page.querySelector(`[id="${id}"]`)?.textContent.trim())).toContain('roles.technicalRole');
      expect(new Set(boxes().map(({ id }) => id)).size).toBe(boxes().length);
    });

    it('should keep an authority created by hand when another role changes', () => {
      mockRoles();
      const update = vi.spyOn(userManagementService, 'update').mockReturnValue(new Subject());
      edit(['ROLE_C_1', 'ROLE_OLD']);
      boxes()
        .find(({ dataset }) => dataset.role === 'ROLE_C_2')!
        .click();
      boxes()
        .find(({ dataset }) => dataset.role === 'ROLE_C_1')!
        .click();
      comp.save();

      expect(update).toHaveBeenCalledWith(expect.objectContaining({ authorities: ['ROLE_OLD', 'ROLE_C_2'] }));
    });

    it('should keep the roles of the user when the list cannot be read', () => {
      vi.spyOn(TestBed.inject(RoleService), 'query').mockReturnValue(throwError(() => new Error('unavailable')));
      const update = vi.spyOn(userManagementService, 'update').mockReturnValue(new Subject());
      edit(['ROLE_C_1']);
      comp.save();

      expect(comp.rolesUnavailable()).toBe(true);
      expect(update).toHaveBeenCalledWith(expect.objectContaining({ authorities: ['ROLE_C_1'] }));
    });
  });
});
