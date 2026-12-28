import { type Mock, beforeEach, describe, expect, it, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { fas } from '@fortawesome/free-solid-svg-icons';
import { NgbActiveModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { provideTranslateService } from '@ngx-translate/core';

import { ManagedUserDeactivateDialog } from './managed-user-deactivate-dialog';

describe('Managed user deactivation dialog (B9c)', () => {
  let activeModal: { close: Mock; dismiss: Mock };
  let page: HTMLElement;

  beforeEach(() => {
    activeModal = { close: vi.fn(), dismiss: vi.fn() };
    TestBed.configureTestingModule({
      providers: [provideTranslateService(), { provide: NgbActiveModal, useValue: activeModal }],
    });
    TestBed.inject(FaIconLibrary).addIconPacks(fas);
    const fixture = TestBed.createComponent(ManagedUserDeactivateDialog);
    fixture.componentInstance.login = 'ann';
    fixture.detectChanges();
    page = fixture.nativeElement;
  });

  it('should close with a value only when confirmed', () => {
    expect(page.textContent).toContain('ann');
    page.querySelector<HTMLElement>('[data-cy="deactivateCancel"]')!.click();
    expect(activeModal.dismiss).toHaveBeenCalled();
    expect(activeModal.close).not.toHaveBeenCalled();

    page.querySelector<HTMLElement>('[data-cy="deactivateConfirm"]')!.click();
    expect(activeModal.close).toHaveBeenCalledWith(true);
  });
});
