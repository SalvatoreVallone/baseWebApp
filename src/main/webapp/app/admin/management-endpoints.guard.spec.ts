import { beforeEach, describe, expect, it, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree } from '@angular/router';

import { Observable, firstValueFrom, of } from 'rxjs';

import { AccountService } from 'app/core/auth';
import { ProfileInfo } from 'app/layouts/profiles/profile-info.model';
import { ProfileService } from 'app/layouts/profiles/profile.service';

import { managementEndpointsGuard } from './management-endpoints.guard';
import { AdminPage, ManagementEndpointsService } from './management-endpoints.service';

/** Discovery con i soli endpoint esposti in prod (application-prod.yml). */
const PROD_ENDPOINTS = new Set(['self', 'health', 'info', 'prometheus', 'metrics', 'jhimetrics']);
const DEV_ENDPOINTS = new Set([...PROD_ENDPOINTS, 'configprops', 'env', 'loggers', 'threaddump', 'jhiopenapigroups']);

describe('managementEndpointsGuard', () => {
  let endpoints: ReadonlySet<string>;
  let activeProfiles: string[];

  beforeEach(() => {
    endpoints = PROD_ENDPOINTS;
    activeProfiles = ['prod'];
    TestBed.configureTestingModule({
      providers: [
        { provide: AccountService, useValue: { identity: vi.fn(() => of(null)) } },
        { provide: ManagementEndpointsService, useValue: { exposedEndpoints: vi.fn(() => of(endpoints)) } },
        {
          provide: ProfileService,
          useValue: {
            getProfileInfo: vi.fn(() => of(new ProfileInfo(activeProfiles, undefined, false, activeProfiles.includes('api-docs')))),
          },
        },
      ],
    });
  });

  function run(page: AdminPage): Promise<boolean | UrlTree> {
    const result = TestBed.runInInjectionContext(() =>
      managementEndpointsGuard(page)({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
    ) as Observable<boolean | UrlTree>;
    return firstValueFrom(result);
  }

  function serialize(result: boolean | UrlTree): string | boolean {
    return result instanceof UrlTree ? TestBed.inject(Router).serializeUrl(result) : result;
  }

  it('should allow metrics and redirect configuration, logs and docs to /404 with the prod exposure', async () => {
    expect(await run('metrics')).toBe(true);
    expect(serialize(await run('configuration'))).toBe('/404');
    expect(serialize(await run('logs'))).toBe('/404');
    expect(serialize(await run('docs'))).toBe('/404');
  });

  it('should allow every page with the dev exposure and the api-docs profile', async () => {
    endpoints = DEV_ENDPOINTS;
    activeProfiles = ['dev', 'api-docs'];

    expect(await run('metrics')).toBe(true);
    expect(await run('configuration')).toBe(true);
    expect(await run('logs')).toBe(true);
    expect(await run('docs')).toBe(true);
  });

  it('should redirect docs to /404 without the api-docs profile even if jhiopenapigroups is exposed', async () => {
    endpoints = DEV_ENDPOINTS;
    activeProfiles = ['dev'];

    expect(serialize(await run('docs'))).toBe('/404');
  });

  it('should allow logs when the deploy exposes loggers', async () => {
    endpoints = new Set([...PROD_ENDPOINTS, 'loggers']);

    expect(await run('logs')).toBe(true);
  });
});
