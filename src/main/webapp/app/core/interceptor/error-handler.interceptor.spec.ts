import { beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpClient, HttpContext, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { EventManager } from 'app/core/util';

import { SKIP_ERROR_ALERT, errorHandlerInterceptor } from './error-handler.interceptor';

describe('errorHandlerInterceptor', () => {
  let http: HttpClient;
  let httpMock: HttpTestingController;
  let eventManager: EventManager;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([errorHandlerInterceptor])), provideHttpClientTesting()],
    });

    http = TestBed.inject(HttpClient);
    httpMock = TestBed.inject(HttpTestingController);
    eventManager = TestBed.inject(EventManager);
    vi.spyOn(eventManager, 'broadcast');
  });

  it('should broadcast the http error by default', () => {
    http.get('api/test').subscribe({ error: vi.fn() });

    httpMock.expectOne('api/test').flush(null, { status: 500, statusText: 'Server Error' });

    expect(eventManager.broadcast).toHaveBeenCalledWith(expect.objectContaining({ name: 'baseWebApp.httpError' }));
  });

  it('should not broadcast the http error when SKIP_ERROR_ALERT is set', () => {
    http.get('api/test', { context: new HttpContext().set(SKIP_ERROR_ALERT, true) }).subscribe({ error: vi.fn() });

    httpMock.expectOne('api/test').flush(null, { status: 500, statusText: 'Server Error' });

    expect(eventManager.broadcast).not.toHaveBeenCalled();
  });
});
