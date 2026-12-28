import { beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { NgbActiveModal } from '@ng-bootstrap/ng-bootstrap/modal';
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
      providers: [NgbActiveModal],
    });
    fixture = TestBed.createComponent(UserManagementDeleteDialog);
    comp = fixture.componentInstance;
    service = TestBed.inject(UserManagementService);
    mockActiveModal = TestBed.inject(NgbActiveModal);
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
