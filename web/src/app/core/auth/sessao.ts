export interface DemoDoUsuario {
  readonly criadaEm: string;
  readonly expiraEm: string;
}

export interface Usuario {
  id: number;
  nome: string;
  email: string;
  demo: DemoDoUsuario | null;
}

export interface SessaoResponse {
  tokenAcesso: string;
  expiraEm: string;
  usuario: Usuario;
}
