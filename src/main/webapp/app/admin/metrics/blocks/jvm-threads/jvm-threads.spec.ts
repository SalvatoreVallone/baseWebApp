import { describe, expect, it } from 'vitest';
import { TestBed } from '@angular/core/testing';

import { provideTranslateService } from '@ngx-translate/core';

import { Thread, ThreadState } from 'app/admin/metrics/metrics.model';

import { JvmThreads } from './jvm-threads';

describe('JvmThreads', () => {
  function render(threads: Thread[] | undefined): HTMLElement {
    TestBed.configureTestingModule({ providers: [provideTranslateService()] });
    const fixture = TestBed.createComponent(JvmThreads);
    fixture.componentRef.setInput('threads', threads);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('should show the thread stats and the Expand button when the thread dump is available', () => {
    const element = render([{ threadName: 'main', threadState: ThreadState.Runnable } as Thread]);

    expect(element.querySelector('ngb-progressbar')).not.toBeNull();
    expect(element.querySelector('button')).not.toBeNull();
    expect(element.querySelector('[jhiTranslate="metrics.jvm.threads.unavailable"]')).toBeNull();
  });

  it('should explain that the thread dump is not available when threads are missing (B4d)', () => {
    const element = render(undefined);

    expect(element.querySelector('[jhiTranslate="metrics.jvm.threads.unavailable"]')).not.toBeNull();
    expect(element.querySelector('ngb-progressbar')).toBeNull();
    expect(element.querySelector('button')).toBeNull();
  });
});
