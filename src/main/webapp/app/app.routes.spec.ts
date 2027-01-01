import { beforeEach, describe, expect, it, vi } from 'vitest';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Route, Router, Routes, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { fas } from '@fortawesome/free-solid-svg-icons';
import { provideTranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';

import { Account, AccountService, userRouteAccessService } from 'app/core/auth';
import { Authority } from 'app/shared/jhipster/constants';

import routes from './app.routes';

@Component({ template: '' })
class FakeEntityPage {}

/** Ramo delle entità generate: l'unica rotta con path '' che carica figli. */
function entityBranch(): Route {
  const branch = routes.find(route => route.path === '' && route.loadChildren);
  if (!branch) {
    throw new Error('entity branch not found');
  }
  return branch;
}

/**
 * Rotte dell'app con il ramo delle entità che carica, al posto di entity.routes, una pagina come
 * quelle generate dal JDL: canActivate senza authorities, quindi basta il login.
 */
function routesWithGeneratedEntity(): Routes {
  const generated: Routes = [{ path: 'customer', component: FakeEntityPage, canActivate: [userRouteAccessService] }];
  return routes.map(route => (route === entityBranch() ? { ...route, loadChildren: () => Promise.resolve(generated) } : route));
}

describe('App routes (B7)', () => {
  const user: Account = {
    activated: true,
    authorities: [Authority.USER],
    email: '',
    firstName: null,
    langKey: '',
    lastName: null,
    login: 'user',
    imageUrl: null,
  };
  const admin: Account = { ...user, authorities: [Authority.ADMIN, Authority.USER], login: 'admin' };

  async function navigateAs(account: Account | null, url: string): Promise<string> {
    const accountService = TestBed.inject(AccountService);
    accountService.authenticate(account);
    vi.spyOn(accountService, 'identity').mockReturnValue(of(account));
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(url);
    return TestBed.inject(Router).url;
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideTranslateService(), provideHttpClient(), provideHttpClientTesting(), provideRouter(routesWithGeneratedEntity())],
    });
  });

  it('should reserve the generated entities branch to admins', () => {
    const branch = entityBranch();

    expect(branch.canActivate).toEqual([userRouteAccessService]);
    expect(branch.data?.authorities).toEqual([Authority.ADMIN]);
    expect(branch.canMatch).toBeUndefined();
  });

  it('should send a user to the access denied page for a generated entity', async () => {
    expect(await navigateAs(user, '/customer')).toBe('/accessdenied');
  });

  it('should let an admin open a generated entity', async () => {
    expect(await navigateAs(admin, '/customer')).toBe('/customer');
  });

  it('should send an anonymous visitor to the login page for a generated entity', async () => {
    expect(await navigateAs(null, '/customer')).toBe('/login');
  });

  it.each([
    ['/', '/'],
    ['/accessdenied', '/accessdenied'],
    ['/404', '/404'],
    ['/unknown-page', '/404'],
  ])('should not interfere with %s for users', async (url, expected) => {
    expect(await navigateAs(user, url)).toBe(expected);
  });

  it.each([
    ['/', '/'],
    ['/accessdenied', '/accessdenied'],
    ['/404', '/404'],
    ['/unknown-page', '/404'],
  ])('should not interfere with %s for anonymous visitors', async (url, expected) => {
    expect(await navigateAs(null, url)).toBe(expected);
  });

  // B9b: una rigenerazione di JHipster rimetterebbe le pagine delle authority, i cui pulsanti chiamano API chiuse (405).
  it('should not have the generated authority pages', async () => {
    const { default: entityRoutes } = await import('./entities/entity.routes');

    expect(entityRoutes.map(({ path }) => path)).not.toContain('authority');
  });

  it.each(['/admin/roles', '/admin/roles/new', '/admin/roles/ROLE_C_1/edit'])('should reserve %s to admins', async url => {
    expect(await navigateAs(user, url)).toBe('/accessdenied');
  });

  it('should open the return page of the external login, not the login page (B13)', async () => {
    await navigateAs(null, '/login/external');

    expect(TestBed.inject(Router).routerState.snapshot.root.firstChild?.routeConfig?.path).toBe('login/external');
  });

  // B9c: la rotta sta prima del ramo delle entità, che la chiuderebbe a chi non è amministratore.
  describe('managed users', () => {
    const manager: Account = { ...user, permissions: ['users.manage'] };

    it('should be open to whoever has the permission', async () => {
      TestBed.inject(FaIconLibrary).addIconPacks(fas);
      expect(await navigateAs(manager, '/managed-users/new')).toBe('/managed-users/new');
    });

    it.each(['/managed-users', '/managed-users/new', '/managed-users/roles?login=ann'])(
      'should close %s without the permission',
      async url => {
        expect(await navigateAs(user, url)).toBe('/accessdenied');
      },
    );

    it.each(['/customer', '/admin/roles'])('should not open %s, for administrators', async url => {
      expect(await navigateAs(manager, url)).toBe('/accessdenied');
    });
  });
});
