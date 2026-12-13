import { Component, OnInit, inject, signal } from '@angular/core';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { Observable, combineLatest, map, of, switchMap } from 'rxjs';

import { ManagementEndpointsService } from 'app/admin/management-endpoints.service';
import { TranslateDirective } from 'app/shared/language';

import { JvmMemory } from './blocks/jvm-memory/jvm-memory';
import { JvmThreads } from './blocks/jvm-threads/jvm-threads';
import { MetricsCache } from './blocks/metrics-cache/metrics-cache';
import { MetricsDatasource } from './blocks/metrics-datasource/metrics-datasource';
import { MetricsEndpointsRequests } from './blocks/metrics-endpoints-requests/metrics-endpoints-requests';
import { MetricsGarbageCollector } from './blocks/metrics-garbagecollector/metrics-garbagecollector';
import { MetricsRequest } from './blocks/metrics-request/metrics-request';
import { MetricsSystem } from './blocks/metrics-system/metrics-system';
import { MetricsModel, Thread } from './metrics.model';
import { MetricsService } from './metrics.service';

@Component({
  selector: 'jhi-metrics',
  templateUrl: './metrics.html',
  imports: [
    TranslateDirective,
    FontAwesomeModule,
    JvmMemory,
    JvmThreads,
    MetricsCache,
    MetricsDatasource,
    MetricsEndpointsRequests,
    MetricsGarbageCollector,
    MetricsRequest,
    MetricsSystem,
  ],
})
export default class Metrics implements OnInit {
  readonly metrics = signal<MetricsModel | undefined>(undefined);
  readonly threads = signal<Thread[] | undefined>(undefined);
  readonly updatingMetrics = signal(true);

  private readonly metricsService = inject(MetricsService);
  private readonly managementEndpointsService = inject(ManagementEndpointsService);

  ngOnInit(): void {
    this.refresh();
  }

  refresh(): void {
    this.updatingMetrics.set(true);
    // B4d: threaddump si chiama solo se il deploy lo espone; senza, threads resta undefined e il
    // blocco Threads mostra che il dump non è disponibile.
    const threads$: Observable<Thread[] | undefined> = this.managementEndpointsService
      .exposedEndpoints()
      .pipe(
        switchMap(endpoints =>
          endpoints.has('threaddump') ? this.metricsService.threadDump().pipe(map(dump => dump.threads)) : of(undefined),
        ),
      );
    combineLatest([this.metricsService.getMetrics(), threads$]).subscribe(([metrics, threads]) => {
      this.metrics.set(metrics);
      this.threads.set(threads);
      this.updatingMetrics.set(false);
    });
  }

  metricsKeyExistsAndObjectNotEmpty(key: keyof MetricsModel): boolean {
    const value = this.metrics()?.[key];
    return Boolean(value && Object.keys(value).length > 0);
  }
}
