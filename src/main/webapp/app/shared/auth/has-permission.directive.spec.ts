import { beforeEach, describe, expect, it } from 'vitest';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { provideTranslateService } from '@ngx-translate/core';

import { Account, AccountService } from 'app/core/auth';

import HasPermissionDirective from './has-permission.directive';

@Component({
  imports: [HasPermissionDirective],
  template: `<div *jhiHasPermission="permissions()">content</div>`,
})
class TestHasPermissionDirective {
  readonly permissions = signal<string | string[]>('invoices.read');
}

describe('HasPermissionDirective (B9b)', () => {
  let fixture: ComponentFixture<TestHasPermissionDirective>;
  let accountService: AccountService;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideTranslateService(), provideHttpClientTesting()] });
    accountService = TestBed.inject(AccountService);
    fixture = TestBed.createComponent(TestHasPermissionDirective);
  });

  function copiesFor(permissions: string[] | null): number {
    accountService.authenticate(permissions && ({ login: 'john', authorities: [], permissions } as unknown as Account));
    fixture.detectChanges();
    return (fixture.nativeElement as HTMLElement).querySelectorAll('div').length;
  }

  it('should follow the permissions of the account', () => {
    expect(copiesFor(null)).toBe(0);
    expect(copiesFor(['invoices.write'])).toBe(0);
    expect(copiesFor(['invoices.read'])).toBe(1);
    expect(copiesFor([])).toBe(0);
  });

  it('should need only one of the permissions, and show the content once', () => {
    fixture.componentInstance.permissions.set(['invoices.read', 'invoices.write']);
    expect(copiesFor(['invoices.write'])).toBe(1);

    fixture.componentInstance.permissions.set('invoices.write');
    expect(copiesFor(['invoices.write'])).toBe(1);
  });
});
