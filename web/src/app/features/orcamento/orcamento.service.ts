import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export type NivelDoOrcamento = 'DENTRO' | 'PERTO' | 'PASSOU';

export interface ResumoDoOrcamento {
  readonly limites: number;
  readonly orcado: number;
  readonly gasto: number;
  readonly previsto: number;
  readonly percentual: number;
  readonly nivel: NivelDoOrcamento;
  readonly sobra: number;
  readonly passou: number;
  readonly passaComPrevisto: number | null;
  readonly perto: number;
  readonly acima: number;
}

export interface LinhaDoOrcamento {
  readonly id: number;
  readonly nome: string;
  readonly nomeDaPrincipal: string | null;
  readonly arquivada: boolean;
  readonly direto: boolean;
  readonly limite: number | null;
  readonly gasto: number;
  readonly previsto: number;
  readonly percentual: number | null;
  readonly nivel: NivelDoOrcamento | null;
  readonly sobra: number | null;
  readonly passou: number | null;
  readonly passaComPrevisto: number | null;
  readonly subcategorias: readonly LinhaDoOrcamento[];
}

export interface CategoriaFora {
  readonly id: number | null;
  readonly nome: string;
  readonly arquivada: boolean;
  readonly valor: number;
}

export interface ForaDoOrcamento {
  readonly total: number;
  readonly categorias: readonly CategoriaFora[];
}

export interface CopiaDoOrcamento {
  readonly mes: string;
  readonly limites: number;
  readonly orcado: number;
  readonly arquivadas: number;
}

export interface OrcamentoDoMes {
  readonly mes: string;
  readonly mesAtual: string;
  readonly primeiroMes: string;
  readonly ultimoMes: string;
  readonly editavel: boolean;
  readonly resumo: ResumoDoOrcamento | null;
  readonly categorias: readonly LinhaDoOrcamento[];
  readonly fora: ForaDoOrcamento;
  readonly despesasDoMes: number;
  readonly copia: CopiaDoOrcamento | null;
}

export interface LimiteDaCategoria {
  readonly id: number;
  readonly nome: string;
  readonly principalId: number | null;
  readonly limite: number | null;
  readonly gastoDoMesAnterior: number;
}

export interface LimitesDoMes {
  readonly mes: string;
  readonly mesAnterior: string;
  readonly categorias: readonly LimiteDaCategoria[];
}

export interface LimiteParaSalvar {
  readonly categoriaId: number;
  readonly limite: number;
}

export interface Copiado {
  readonly de: string;
  readonly limites: number;
  readonly arquivadas: number;
}

@Injectable({ providedIn: 'root' })
export class OrcamentoService {
  private readonly http = inject(HttpClient);

  doMes(mes: string | null): Observable<OrcamentoDoMes> {
    return this.http.get<OrcamentoDoMes>('/api/orcamento', { params: mes === null ? {} : { mes } });
  }

  limites(mes: string): Observable<LimitesDoMes> {
    return this.http.get<LimitesDoMes>('/api/orcamento/limites', { params: { mes } });
  }

  salvar(mes: string, limites: readonly LimiteParaSalvar[]): Observable<void> {
    return this.http.put<void>('/api/orcamento/limites', { limites }, { params: { mes } });
  }

  copiar(mes: string): Observable<Copiado> {
    return this.http.post<Copiado>('/api/orcamento/copia', null, { params: { mes } });
  }
}
