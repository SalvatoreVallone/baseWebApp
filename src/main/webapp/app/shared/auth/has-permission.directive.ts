import { Directive, TemplateRef, ViewContainerRef, computed, effect, inject, input } from '@angular/core';

import { AccountService } from 'app/core/auth';

/**
 * Mostra un elemento solo se l'utente ha il permesso, o almeno uno di quelli indicati (B9b). Un amministratore li ha tutti.
 *
 * ```
 *     <some-element *jhiHasPermission="'invoices.read'">...</some-element>
 *
 *     <some-element *jhiHasPermission="['invoices.read', 'invoices.write']">...</some-element>
 * ```
 */
@Directive({
  selector: '[jhiHasPermission]',
})
export default class HasPermissionDirective {
  readonly permissions = input.required<string | string[]>({ alias: 'jhiHasPermission' });

  private readonly templateRef = inject(TemplateRef<any>);
  private readonly viewContainerRef = inject(ViewContainerRef);

  constructor() {
    const accountService = inject(AccountService);
    const allowed = computed(() => accountService.hasPermission(this.permissions()));

    effect(() => {
      this.viewContainerRef.clear();
      if (allowed()) {
        this.viewContainerRef.createEmbeddedView(this.templateRef);
      }
    });
  }
}
