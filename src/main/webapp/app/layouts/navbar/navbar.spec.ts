import { beforeEach, describe, expect, it, vi } from 'vitest';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { fas } from '@fortawesome/free-solid-svg-icons';
import { provideTranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';

import { ManagementEndpointsService } from 'app/admin/management-endpoints.service';

import { Account, AccountService } from 'app/core/auth';
import { ProfileInfo } from 'app/layouts/profiles/profile-info.model';
import { ProfileService } from 'app/layouts/profiles/profile.service';
import { LoginService } from 'app/login/login.service';
import { Authority } from 'app/shared/jhipster/constants';

import Navbar from './navbar';

describe('Navbar Component', () => {
  let comp: Navbar;
  let fixture: ComponentFixture<Navbar>;
  let accountService: AccountService;
  let profileService: ProfileService;
  const account: Account = {
    activated: true,
    authorities: [],
    email: '',
    firstName: 'John',
    langKey: '',
    lastName: 'Doe',
    login: 'john.doe',
    imageUrl: '',
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        {
          provide: ActivatedRoute,
          useValue: {},
        },
        provideHttpClientTesting(),
        LoginService,
      ],
    });
  });

  beforeEach(() => {
    fixture = TestBed.createComponent(Navbar);
    comp = fixture.componentInstance;
    accountService = TestBed.inject(AccountService);
    profileService = TestBed.inject(ProfileService);
  });

  it('should call profileService.getProfileInfo on init', () => {
    // GIVEN
    vi.spyOn(profileService, 'getProfileInfo').mockReturnValue(of(new ProfileInfo()));

    // WHEN
    comp.ngOnInit();

    // THEN
    expect(profileService.getProfileInfo).toHaveBeenCalled();
  });

  it('should hold current authenticated user in variable account', () => {
    // WHEN
    comp.ngOnInit();

    // THEN
    expect(comp.account()).toBeNull();

    // WHEN
    accountService.authenticate(account);

    // THEN
    expect(comp.account()).toEqual(account);

    // WHEN
    accountService.authenticate(null);

    // THEN
    expect(comp.account()).toBeNull();
  });

  it('should hold current authenticated user in variable account if user is authenticated before page load', () => {
    // GIVEN
    accountService.authenticate(account);

    // WHEN
    comp.ngOnInit();

    // THEN
    expect(comp.account()).toEqual(account);

    // WHEN
    accountService.authenticate(null);

    // THEN
    expect(comp.account()).toBeNull();
  });

  describe('entities menu (B7)', () => {
    function entitiesMenuShown(authorities: string[] | null): boolean {
      vi.spyOn(profileService, 'getProfileInfo').mockReturnValue(of(new ProfileInfo()));
      TestBed.inject(FaIconLibrary).addIconPacks(fas);
      accountService.authenticate(authorities ? { ...account, authorities } : null);

      fixture.detectChanges();

      return fixture.nativeElement.querySelector('[data-cy="entity"]') !== null;
    }

    it('should hide the entities menu from anonymous visitors', () => {
      expect(entitiesMenuShown(null)).toBe(false);
    });

    it('should hide the entities menu from users without ROLE_ADMIN', () => {
      expect(entitiesMenuShown([Authority.USER])).toBe(false);
    });

    it('should show the entities menu to admins', () => {
      expect(entitiesMenuShown([Authority.ADMIN, Authority.USER])).toBe(true);
    });
  });

  describe('managed users (B9c)', () => {
    function isManagedUsersShown(authorities: string[], permissions: string[]): boolean {
      vi.spyOn(profileService, 'getProfileInfo').mockReturnValue(of(new ProfileInfo()));
      TestBed.inject(FaIconLibrary).addIconPacks(fas);
      accountService.authenticate({ ...account, authorities, permissions });

      fixture.detectChanges();

      return fixture.nativeElement.querySelector('[data-cy="managedUsersMenu"]') !== null;
    }

    it('should be shown to whoever manages users without being an administrator', () => {
      expect(isManagedUsersShown(['ROLE_C_1'], ['users.manage'])).toBe(true);
    });

    it('should be hidden without the permission', () => {
      expect(isManagedUsersShown(['ROLE_C_1'], ['invoices.read'])).toBe(false);
    });

    it('should be hidden from administrators, who have their own page', () => {
      expect(isManagedUsersShown([Authority.ADMIN], ['users.manage'])).toBe(false);
    });
  });

  describe('admin menu (B4d)', () => {
    const PROD_ENDPOINTS = ['self', 'health', 'info', 'prometheus', 'metrics', 'jhimetrics'];
    const DEV_ENDPOINTS = [...PROD_ENDPOINTS, 'configprops', 'env', 'loggers', 'threaddump', 'jhiopenapigroups'];

    function renderAdminMenu(endpoints: string[], activeProfiles: string[]): string[] {
      const managementEndpointsService = TestBed.inject(ManagementEndpointsService);
      const exposedEndpoints = vi.spyOn(managementEndpointsService, 'exposedEndpoints').mockReturnValue(of(new Set(endpoints)));
      vi.spyOn(profileService, 'getProfileInfo').mockReturnValue(
        of(new ProfileInfo(activeProfiles, undefined, activeProfiles.includes('prod'), activeProfiles.includes('api-docs'))),
      );
      TestBed.inject(FaIconLibrary).addIconPacks(fas);
      accountService.authenticate({ ...account, authorities: [Authority.ADMIN] });

      fixture.detectChanges();

      expect(exposedEndpoints).toHaveBeenCalled();
      const links = fixture.nativeElement.querySelectorAll('[data-cy="adminMenu"] a.dropdown-item');
      return Array.from(links as NodeListOf<HTMLAnchorElement>).map(link => link.getAttribute('href') ?? '');
    }

    it('should show only Metrics and Health among the management pages with the prod exposure', () => {
      const links = renderAdminMenu(PROD_ENDPOINTS, ['prod']);

      expect(links).toEqual(['/user-management', '/admin/roles', '/admin/metrics', '/admin/health']);
    });

    it('should show every page with the dev exposure and the api-docs profile', () => {
      const links = renderAdminMenu(DEV_ENDPOINTS, ['dev', 'api-docs']);

      expect(links).toEqual([
        '/user-management',
        '/admin/roles',
        '/admin/metrics',
        '/admin/health',
        '/admin/configuration',
        '/admin/logs',
        '/admin/docs',
      ]);
    });

    it('should show Logs when the deploy exposes loggers', () => {
      const links = renderAdminMenu([...PROD_ENDPOINTS, 'loggers'], ['prod']);

      expect(links).toContain('/admin/logs');
      expect(links).not.toContain('/admin/configuration');
    });

    it('should hide API without the api-docs profile even if jhiopenapigroups is exposed', () => {
      const links = renderAdminMenu(DEV_ENDPOINTS, ['dev']);

      expect(links).not.toContain('/admin/docs');
    });
  });
});
