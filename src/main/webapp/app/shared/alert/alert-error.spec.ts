import { beforeEach, describe, expect, it } from 'vitest';
import { HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { WritableSignal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { provideTranslateService } from '@ngx-translate/core';

import { AlertModel, AlertService, EventManager } from 'app/core/util';
import { MESSAGE_ERROR_HEADER_NAME, MESSAGE_PARAM_HEADER_NAME } from 'app/shared/jhipster/constants';
import { ProblemWithMessageType } from 'app/shared/jhipster/problem-details';

import { AlertError } from './alert-error';

describe('Alert Error Component', () => {
  let comp: AlertError;
  let fixture: ComponentFixture<AlertError>;
  let eventManager: EventManager;
  let alertService: AlertService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideTranslateService(), EventManager, AlertService],
    });
  });

  beforeEach(() => {
    fixture = TestBed.createComponent(AlertError);
    comp = fixture.componentInstance;
    eventManager = TestBed.inject(EventManager);
    alertService = TestBed.inject(AlertService);
    alertService.addAlert = (alert: AlertModel, alerts?: WritableSignal<AlertModel[]>) => {
      alerts?.update(current => [...current, alert]);
      return alert;
    };
  });

  describe('Error Handling', () => {
    it('should display an alert on status 0', () => {
      // GIVEN
      eventManager.broadcast({ name: 'baseWebApp.httpError', content: { status: 0 } });
      // THEN
      expect(comp.alerts()).toHaveLength(1);
      expect(comp.alerts()[0].translationKey).toBe('error.server.not.reachable');
    });

    it('should display an alert on status 404', () => {
      // GIVEN
      eventManager.broadcast({ name: 'baseWebApp.httpError', content: { status: 404 } });
      // THEN
      expect(comp.alerts()).toHaveLength(1);
      expect(comp.alerts()[0].translationKey).toBe('error.url.not.found');
    });

    // B9b: un ruolo che non esiste più
    it('should display the message of a 404 problem that has its own', () => {
      eventManager.broadcast({ name: 'baseWebApp.httpError', content: { status: 404, error: { message: 'error.roleNotFound' } } });

      expect(comp.alerts()[0].translationKey).toBe('error.roleNotFound');
    });

    it.each([null, 'Not Found', { message: 'error.http.404' }])('should not talk about a page on a 404 with body %j', error => {
      eventManager.broadcast({ name: 'baseWebApp.httpError', content: { status: 404, error } });

      expect(comp.alerts()[0].translationKey).toBe('error.url.not.found');
    });

    it('should pass the params of a problem as text, never as HTML', () => {
      const params = { roles: ['<b>Clerk</b>', '<img src=x onerror=alert(1)>', 'Bar & Co'], count: 2 };
      eventManager.broadcast({ name: 'baseWebApp.httpError', content: { status: 409, error: { message: 'error.roleAssigned', params } } });

      expect(comp.alerts()[0].translationParams).toEqual({
        roles: ['&lt;b&gt;Clerk&lt;/b&gt;', '&lt;img src=x onerror=alert(1)&gt;', 'Bar &amp; Co'],
        count: 2,
      });
    });

    it('should display an alert on generic error', () => {
      // GIVEN
      eventManager.broadcast({ name: 'baseWebApp.httpError', content: { error: { message: 'Error Message' } } });
      eventManager.broadcast({ name: 'baseWebApp.httpError', content: { error: 'Second Error Message' } });
      // THEN
      expect(comp.alerts()).toHaveLength(2);
      expect(comp.alerts()[0].translationKey).toBe('Error Message');
      expect(comp.alerts()[1].translationKey).toBe('Second Error Message');
    });

    // B9: il 409 dell'ultimo amministratore, come lo restituisce ExceptionTranslator
    it('should display the translated message of a 409 problem', () => {
      // GIVEN
      const response = new HttpErrorResponse({
        url: 'http://localhost:8080/api/admin/users/admin',
        headers: new HttpHeaders(),
        status: 409,
        statusText: 'Conflict',
        error: {
          type: 'https://www.jhipster.tech/problem/last-admin',
          title: 'Conflict',
          status: 409,
          detail: 'At least one active administrator is required',
          path: '/api/admin/users/admin',
          message: 'error.lastAdmin',
        },
      });
      eventManager.broadcast({ name: 'baseWebApp.httpError', content: response });
      // THEN
      expect(comp.alerts()).toHaveLength(1);
      expect(comp.alerts()[0].translationKey).toBe('error.lastAdmin');
    });

    it('should display an alert on status 400 for generic error', () => {
      // GIVEN
      const response = new HttpErrorResponse({
        url: 'http://localhost:8080/api/foos',
        headers: new HttpHeaders(),
        status: 400,
        statusText: 'Bad Request',
        error: {
          type: ProblemWithMessageType,
          title: 'Bad Request',
          status: 400,
          path: '/api/foos',
          message: 'error.validation',
        },
      });
      eventManager.broadcast({ name: 'baseWebApp.httpError', content: response });
      // THEN
      expect(comp.alerts()).toHaveLength(1);
      expect(comp.alerts()[0].translationKey).toBe('error.validation');
    });

    it('should display an alert on status 400 for generic error without message', () => {
      // GIVEN
      const response = new HttpErrorResponse({
        url: 'http://localhost:8080/api/foos',
        headers: new HttpHeaders(),
        status: 400,
        error: 'Bad Request',
      });
      eventManager.broadcast({ name: 'baseWebApp.httpError', content: response });
      // THEN
      expect(comp.alerts()).toHaveLength(1);
      expect(comp.alerts()[0].translationKey).toBe('Bad Request');
    });

    it.each([400, 403, 503])('should fall back to the status message on status %i without body', status => {
      // GIVEN
      const response = new HttpErrorResponse({ url: 'http://localhost:8080/api/foos', headers: new HttpHeaders(), status, error: null });
      eventManager.broadcast({ name: 'baseWebApp.httpError', content: response });
      // THEN
      expect(comp.alerts()).toHaveLength(1);
      expect(comp.alerts()[0].translationKey).toBe(`error.http.${status}`);
    });

    it('should display an alert on status 400 for invalid parameters', () => {
      // GIVEN
      const response = new HttpErrorResponse({
        url: 'http://localhost:8080/api/foos',
        headers: new HttpHeaders(),
        status: 400,
        statusText: 'Bad Request',
        error: {
          type: ProblemWithMessageType,
          title: 'Method argument not valid',
          status: 400,
          path: '/api/foos',
          message: 'error.validation',
          fieldErrors: [{ objectName: 'foo', field: 'minField', message: 'Min' }],
        },
      });
      eventManager.broadcast({ name: 'baseWebApp.httpError', content: response });
      // THEN
      expect(comp.alerts()).toHaveLength(1);
      expect(comp.alerts()[0].translationKey).toBe('error.Size');
    });

    it('should display an alert on status 400 for error headers', () => {
      // GIVEN
      const response = new HttpErrorResponse({
        url: 'http://localhost:8080/api/foos',
        headers: new HttpHeaders().append(MESSAGE_ERROR_HEADER_NAME, 'header.error').append(MESSAGE_PARAM_HEADER_NAME, 'foo'),
        status: 400,
        statusText: 'Bad Request',
        error: {
          status: 400,
          message: 'error.validation',
        },
      });
      eventManager.broadcast({ name: 'baseWebApp.httpError', content: response });
      // THEN
      expect(comp.alerts()).toHaveLength(1);
      expect(comp.alerts()[0].translationKey).toBe('header.error');
    });

    it('should display an alert on status 500 with detail', () => {
      // GIVEN
      const response = new HttpErrorResponse({
        url: 'http://localhost:8080/api/foos',
        headers: new HttpHeaders(),
        status: 500,
        statusText: 'Internal server error',
        error: {
          status: 500,
          message: 'error.http.500',
          detail: 'Detailed error message',
        },
      });
      eventManager.broadcast({ name: 'baseWebApp.httpError', content: response });
      // THEN
      expect(comp.alerts()).toHaveLength(1);
      expect(comp.alerts()[0].translationKey).toBe('error.http.500');
    });
  });
});
