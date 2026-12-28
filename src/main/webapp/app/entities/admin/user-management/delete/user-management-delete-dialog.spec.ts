import { beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { faBan, faTrash } from '@fortawesome/free-solid-svg-icons';
import { NgbActiveModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { TranslateService, provideTranslateService } from '@ngx-translate/core';
import { config, of, throwError } from 'rxjs';

import { UserManagementService } from '../service/user-management.service';

import { UserManagementDeleteDialog } from './user-management-delete-dialog';

describe('UserManagement Management Delete Component', () => {
  let comp: UserManagementDeleteDialog;
  let fixture: ComponentFixture<UserManagementDeleteDialog>;
  let service: UserManagementService;
  let mockActiveModal: NgbActiveModal;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [NgbActiveModal, provideTranslateService()],
    });
    fixture = TestBed.createComponent(UserManagementDeleteDialog);
    comp = fixture.componentInstance;
    service = TestBed.inject(UserManagementService);
    mockActiveModal = TestBed.inject(NgbActiveModal);
  });

  it('should ask the confirmation with the login of the user', () => {
    // GIVEN
    TestBed.inject(FaIconLibrary).addIcons(faBan, faTrash);
    const translateService = TestBed.inject(TranslateService);
    translateService.setTranslation('en', { userManagement: { delete: { question: 'Delete user {{ login }}?' } } });
    translateService.use('en');

    // WHEN
    comp.userManagement = { id: 1, login: 'maria' };
    fixture.detectChanges();

    // THEN
    expect(fixture.nativeElement.querySelector('#jhi-delete-userManagement-heading').textContent).toBe('Delete user maria?');
  });

  describe('confirmDelete', () => {
    it('should call delete service on confirmDelete', () => {
      // GIVEN
      vi.spyOn(service, 'delete').mockReturnValue(of(undefined));
      vi.spyOn(mockActiveModal, 'close');

      // WHEN
      comp.confirmDelete('ABC');

      // THEN
      expect(service.delete).toHaveBeenCalledWith('ABC');
      expect(mockActiveModal.close).toHaveBeenCalledWith('deleted');
    });

    it('should stay open without an unhandled error when the server refuses', () => {
      // GIVEN
      vi.useFakeTimers();
      const onUnhandledError = vi.fn();
      config.onUnhandledError = onUnhandledError;
      vi.spyOn(service, 'delete').mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
      vi.spyOn(mockActiveModal, 'close');

      try {
        // WHEN
        comp.confirmDelete('ABC');
        vi.runAllTimers();
      } finally {
        config.onUnhandledError = null;
        vi.useRealTimers();
      }

      // THEN
      expect(onUnhandledError).not.toHaveBeenCalled();
      expect(mockActiveModal.close).not.toHaveBeenCalled();
    });
  });

  describe('cancel', () => {
    it('should not call delete service on cancel', () => {
      // GIVEN
      vi.spyOn(service, 'delete');
      vi.spyOn(mockActiveModal, 'close');
      vi.spyOn(mockActiveModal, 'dismiss');

      // WHEN
      comp.cancel();

      // THEN
      expect(service.delete).not.toHaveBeenCalled();
      expect(mockActiveModal.close).not.toHaveBeenCalled();
      expect(mockActiveModal.dismiss).toHaveBeenCalled();
    });
  });
});
