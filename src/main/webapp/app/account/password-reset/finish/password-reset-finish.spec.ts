import { beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpErrorResponse } from '@angular/common/http';
import { ElementRef } from '@angular/core';
import { ComponentFixture, TestBed, inject } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';

import { provideTranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';

import PasswordResetFinish from './password-reset-finish';
import { PasswordResetFinishService } from './password-reset-finish.service';

describe('PasswordResetFinish', () => {
  let fixture: ComponentFixture<PasswordResetFinish>;
  let comp: PasswordResetFinish;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        {
          provide: ActivatedRoute,
          useValue: { queryParams: of({ key: 'XYZPDQ' }) },
        },
      ],
    });
  });

  beforeEach(() => {
    fixture = TestBed.createComponent(PasswordResetFinish);
    comp = fixture.componentInstance;
    comp.ngOnInit();
  });

  it('should define its initial state', () => {
    expect(comp.initialized()).toBe(true);
    expect(comp.key()).toEqual('XYZPDQ');
  });

  it('sets focus after the view has been initialized', () => {
    const node = {
      focus: vi.fn(),
    };
    vi.spyOn(comp, 'newPassword').mockReturnValue(new ElementRef(node));

    comp.ngAfterViewInit();

    expect(node.focus).toHaveBeenCalled();
  });

  it('focuses the new password input of the rendered template', () => {
    fixture.detectChanges();

    expect(document.activeElement).toBe(fixture.nativeElement.querySelector('#newPassword'));
  });

  it('should ensure the two passwords entered match', () => {
    comp.passwordForm.patchValue({
      newPassword: 'password',
      confirmPassword: 'non-matching',
    });

    comp.finishReset();

    expect(comp.doNotMatch()).toBe(true);
  });

  it('should update success to true after resetting password', inject(
    [PasswordResetFinishService],
    (service: PasswordResetFinishService) => {
      vi.spyOn(service, 'save').mockReturnValue(of({}));
      comp.passwordForm.patchValue({
        newPassword: 'password',
        confirmPassword: 'password',
      });

      comp.finishReset();

      expect(service.save).toHaveBeenCalledWith('XYZPDQ', 'password');
      expect(comp.success()).toBe(true);
    },
  ));

  it('should notify of generic error', inject([PasswordResetFinishService], (service: PasswordResetFinishService) => {
    vi.spyOn(service, 'save').mockReturnValue(throwError(Error));
    comp.passwordForm.patchValue({
      newPassword: 'password',
      confirmPassword: 'password',
    });

    comp.finishReset();

    expect(service.save).toHaveBeenCalledWith('XYZPDQ', 'password');
    expect(comp.success()).toBe(false);
    expect(comp.error()).toBe(true);
    expect(comp.rateLimited()).toBe(false);
  }));

  it('should notify of the rate limit instead of the generic error', () => {
    vi.spyOn(TestBed.inject(PasswordResetFinishService), 'save').mockReturnValue(throwError(() => new HttpErrorResponse({ status: 429 })));

    comp.finishReset();
    fixture.detectChanges();

    expect(comp.rateLimited()).toBe(true);
    expect(comp.error()).toBe(false);
    expect(fixture.nativeElement.querySelector('[data-cy="rateLimited"]')).not.toBeNull();
  });

  it.each(['newPassword', 'confirmPassword'] as const)('should limit %s to 72 bytes', field => {
    const control = comp.passwordForm.controls[field];

    control.setValue('a'.repeat(72));
    expect(control.valid).toBe(true);
    control.setValue('è'.repeat(40));
    expect(control.hasError('maxlength')).toBe(true);
  });
});

describe('PasswordResetFinish without key', () => {
  it('renders the missing key message without the password form', () => {
    TestBed.configureTestingModule({
      providers: [provideTranslateService(), { provide: ActivatedRoute, useValue: { queryParams: of({}) } }],
    });
    const fixture = TestBed.createComponent(PasswordResetFinish);

    fixture.detectChanges();

    expect(fixture.componentInstance.newPassword()).toBeUndefined();
    expect(fixture.nativeElement.querySelector('#newPassword')).toBeNull();
  });
});
