import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { provideTranslateService } from '@ngx-translate/core';

import { serverApiUrl } from 'app/config';
import { Account, AccountService } from 'app/core/auth';
import { SKIP_ERROR_ALERT } from 'app/core/interceptor/error-handler.interceptor';
import { Authority } from 'app/shared/jhipster/constants';

import { ManagementEndpointsService, isAdminPageAvailable } from './management-endpoints.service';

const discoveryUrl = `${serverApiUrl}management`;

/** Discovery con i soli endpoint esposti in prod (application-prod.yml). */
const PROD_DISCOVERY = {
  _links: {
    self: {},
    health: {},
    'health-path': {},
    info: {},
    prometheus: {},
    metrics: {},
    'metrics-requiredMetricName': {},
    jhimetrics: {},
  },
};

function account(login: string, authorities: string[]): Account {
  return { activated: true, authorities, email: '', firstName: '', langKey: '', lastName: '', login, imageUrl: '' };
}

describe('ManagementEndpointsService', () => {
  let service: ManagementEndpointsService;
  let accountService: AccountService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideTranslateService(), provideHttpClientTesting()],
    });
    service = TestBed.inject(ManagementEndpointsService);
    accountService = TestBed.inject(AccountService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should not call the discovery for anonymous users', () => {
    let endpoints: ReadonlySet<string> | undefined;
    service.exposedEndpoints().subscribe(value => (endpoints = value));

    httpMock.expectNone(discoveryUrl);
    expect(endpoints?.size).toBe(0);
  });

  it('should not call the discovery for users without ROLE_ADMIN', () => {
    accountService.authenticate(account('user', [Authority.USER]));

    let endpoints: ReadonlySet<string> | undefined;
    service.exposedEndpoints().subscribe(value => (endpoints = value));

    httpMock.expectNone(discoveryUrl);
    expect(endpoints?.size).toBe(0);
  });

  it('should read the exposed endpoints once for an admin, without error alerts', () => {
    accountService.authenticate(account('admin', [Authority.ADMIN]));

    let endpoints: ReadonlySet<string> | undefined;
    service.exposedEndpoints().subscribe(value => (endpoints = value));
    const req = httpMock.expectOne({ method: 'GET', url: discoveryUrl });
    expect(req.request.context.get(SKIP_ERROR_ALERT)).toBe(true);
    req.flush(PROD_DISCOVERY);

    expect(endpoints?.has('jhimetrics')).toBe(true);
    expect(endpoints?.has('loggers')).toBe(false);

    // Seconda richiesta: dalla cache, nessuna chiamata.
    service.exposedEndpoints().subscribe(value => (endpoints = value));
    httpMock.expectNone(discoveryUrl);
    expect(endpoints?.has('jhimetrics')).toBe(true);
  });

  it('should read the discovery again when the account changes', () => {
    accountService.authenticate(account('admin', [Authority.ADMIN]));
    service.exposedEndpoints().subscribe();
    httpMock.expectOne(discoveryUrl).flush(PROD_DISCOVERY);

    // Logout: niente chiamate, insieme vuoto.
    accountService.authenticate(null);
    let endpoints: ReadonlySet<string> | undefined;
    service.exposedEndpoints().subscribe(value => (endpoints = value));
    httpMock.expectNone(discoveryUrl);
    expect(endpoints?.size).toBe(0);

    // Login con un altro admin, su un deploy che riespone loggers (AC5).
    accountService.authenticate(account('other-admin', [Authority.ADMIN]));
    service.exposedEndpoints().subscribe(value => (endpoints = value));
    httpMock.expectOne(discoveryUrl).flush({ _links: { ...PROD_DISCOVERY._links, loggers: {}, 'loggers-name': {} } });
    expect(endpoints?.has('loggers')).toBe(true);
  });

  it('should treat a failed discovery as no endpoints exposed', () => {
    accountService.authenticate(account('admin', [Authority.ADMIN]));

    let endpoints: ReadonlySet<string> | undefined;
    service.exposedEndpoints().subscribe(value => (endpoints = value));
    httpMock.expectOne(discoveryUrl).flush('error', { status: 500, statusText: 'Server Error' });

    expect(endpoints?.size).toBe(0);
  });

  describe('isAdminPageAvailable', () => {
    it('should require every endpoint of the page', () => {
      const prod = new Set(Object.keys(PROD_DISCOVERY._links));
      expect(isAdminPageAvailable('metrics', prod)).toBe(true);
      expect(isAdminPageAvailable('configuration', prod)).toBe(false);
      expect(isAdminPageAvailable('configuration', new Set(['env']))).toBe(false);
      expect(isAdminPageAvailable('configuration', new Set(['env', 'configprops']))).toBe(true);
      expect(isAdminPageAvailable('logs', new Set(['loggers']))).toBe(true);
      expect(isAdminPageAvailable('docs', prod)).toBe(false);
    });
  });
});
