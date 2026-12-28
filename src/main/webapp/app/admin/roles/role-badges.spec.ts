import { beforeEach, describe, expect, it } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { TranslateService, provideTranslateService } from '@ngx-translate/core';

import { RoleBadges } from './role-badges';
import { aRole, sampleRoles } from './role.test-samples';

describe('RoleBadges (B9b)', () => {
  let fixture: ComponentFixture<RoleBadges>;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideTranslateService({ lang: 'en' })] });
    const translateService = TestBed.inject(TranslateService);
    translateService.setTranslation('en', { roles: { administrator: 'Administrator', registeredUser: 'Registered user' } });
    translateService.setTranslation('it', { roles: { administrator: 'Amministratore', registeredUser: 'Utente registrato' } });
    fixture = TestBed.createComponent(RoleBadges);
  });

  function badges(codes: string[], roles = sampleRoles): string[] {
    fixture.componentRef.setInput('codes', codes);
    fixture.componentRef.setInput('roles', roles);
    fixture.detectChanges();
    return texts();
  }

  const texts = (): string[] =>
    Array.from<HTMLElement>(fixture.nativeElement.querySelectorAll('.badge')).map(badge => badge.textContent.trim());

  it('should show the names, and the code of an authority that is not a role', () => {
    expect(badges(['ROLE_ADMIN', 'ROLE_C_1', 'ROLE_OLD'])).toEqual(['Administrator', 'Manager', 'ROLE_OLD']);
  });

  it('should translate the built-in roles even without the list, and follow the language', () => {
    expect(badges(['ROLE_ADMIN', 'ROLE_USER'], [])).toEqual(['Administrator', 'Registered user']);

    TestBed.inject(TranslateService).use('it');
    fixture.detectChanges();

    expect(texts()).toEqual(['Amministratore', 'Utente registrato']);
  });

  it('should show a name as text, never as HTML', () => {
    const name = '<img src=x onerror=alert(1)>';

    expect(badges(['ROLE_C_9'], [aRole({ code: 'ROLE_C_9', name })])).toEqual([name]);
    expect(fixture.nativeElement.querySelector('img')).toBeNull();
  });
});
