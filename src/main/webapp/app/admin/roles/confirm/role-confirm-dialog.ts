import { Component, inject } from '@angular/core';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { NgbActiveModal, NgbModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { TranslatePipe } from '@ngx-translate/core';
import { Observable, take } from 'rxjs';

import { TranslateDirective } from 'app/shared/language';

/** Che cosa si chiede: `hasChildren` spiega soltanto perché non si può andare avanti. */
export type RoleConfirmation =
  | { kind: 'administrator' }
  | { kind: 'cascade'; roles: string[] }
  | { kind: 'delete'; name: string; users: number }
  | { kind: 'hasChildren'; name: string; roles: string[] };

/** Conferma di un'operazione sui ruoli, con le sue conseguenze (B9b). Si chiude con un valore solo se confermata. */
@Component({
  templateUrl: './role-confirm-dialog.html',
  imports: [FontAwesomeModule, TranslateDirective, TranslatePipe],
})
export class RoleConfirmDialog {
  confirmation?: RoleConfirmation;

  protected readonly activeModal = inject(NgbActiveModal);

  cancel(): void {
    this.activeModal.dismiss();
  }

  confirm(): void {
    this.activeModal.close(true);
  }
}

/** Apre la conferma; emette solo se chi usa la pagina va avanti, e una volta sola anche con un doppio clic durante la chiusura. */
export function confirmRoleChange(modalService: NgbModal, confirmation: RoleConfirmation): Observable<unknown> {
  const modalRef = modalService.open(RoleConfirmDialog, { backdrop: 'static', ariaLabelledBy: 'role-confirm-heading' });
  modalRef.componentInstance.confirmation = confirmation;
  return modalRef.closed.pipe(take(1));
}
