import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export interface ExemploDaDemo {
  readonly nome: string;
  readonly formato: 'OFX' | 'CSV';
  readonly destino: 'CONTA' | 'CARTAO';
  readonly contaId: number | null;
  readonly cartaoId: number | null;
  readonly destinoNome: string;
  readonly fatura: string | null;
  readonly inicio: string;
  readonly fim: string;
  readonly linhas: number;
}

@Injectable({ providedIn: 'root' })
export class DemoService {
  private readonly http = inject(HttpClient);

  exemplos(): Observable<readonly ExemploDaDemo[]> {
    return this.http.get<readonly ExemploDaDemo[]>('/api/demo/exemplos');
  }

  arquivo(nome: string): Observable<Blob> {
    return this.http.get(`/api/demo/exemplos/${encodeURIComponent(nome)}`, { responseType: 'blob' });
  }
}
