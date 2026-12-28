import { Component, inject } from '@angular/core';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { NgbActiveModal } from '@ng-bootstrap/ng-bootstrap/modal';

import { TranslateDirective } from 'app/shared/language';

/** Conferma della disattivazione, che chi gestisce non può annullare (B9c). Si chiude con un valore solo se confermata. */
@Component({
  templateUrl: './managed-user-deactivate-dialog.html',
  imports: [FontAwesomeModule, TranslateDirective],
})
export class ManagedUserDeactivateDialog {
  login?: string;

  protected readonly activeModal = inject(NgbActiveModal);

  cancel(): void {
    this.activeModal.dismiss();
  }

  confirm(): void {
    this.activeModal.close(true);
  }
}
