/**
 * Demonstração (Fatia 08a, ADR 0026): o botão "Entrar como demo" cria um usuário temporário, só do visitante, com 12 meses
 * de dados fictícios que terminam hoje, gravados por SQL em lote a partir de um roteiro puro (RoteiroDaDemo). Tem o limite
 * por IP, o teto de demonstrações ativas, os extratos de exemplo (ExemplosDaDemo, do roteiro do dia da criação), o
 * encerramento e a limpeza das vencidas. Depende de compartilhado e da API UsuariosDaDemo do acesso; ninguém depende dele.
 */
package com.flux.demo;
