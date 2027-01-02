# Homologação da v0.1.0

O que foi executado em um ambiente Linux de teste, em um banco separado, e o que ainda depende do computador do Mestre.

## Executado e aprovado
- Backend: 176 testes, com o almanaque em H2 e em PostgreSQL 17 com as migrations, e com os livros em PostgreSQL. Sem os livros, como na CI,
  rodam 148; os 28 pulados conferem os próprios livros (aparecem como 13, porque um teste com vários casos conta uma vez). Frontend: 37.
- Regras calculadas e o teste de cada uma: [REGRAS.md](REGRAS.md).
- Sessão no navegador (`scripts/ci/sessao.mjs`): campanha, cena, bestiário, iniciativa, ataque, desfazer, Oráculo, queda a 0 PV, cura, mochila,
  turnos, puzzle, névoa e tela dos jogadores, em 2D e em 3D leve, sem erro no console. Roda na CI.
- Oráculo, com os livros: 148 perguntas de mesa em `backend/src/test/resources/perguntas-oraculo.txt`, 142 com o trecho certo em primeiro.
  Uma cita o trecho errado como regra: "O que é proficiência?". Antes do ajuste, só as 74 primeiras foram medidas: 63 certas, 7 erradas.
- Desfazer: sequências sorteadas de 40 ações misturadas voltam passo a passo ao estado exato, e dois pedidos simultâneos não pulam nenhuma.
- Backup, dados apagados e restauração; backup incompleto, adulterado, sem espaço, simultâneo e interrompido no meio da troca.
- Porta 4201: mostra a cena e recusa mesa, fichas, comandos e imagens que não estão na tela.
- Trocar de 2D para 3D 16 vezes: um contexto WebGL vivo e memória estável.

## Falta executar no computador do Mestre
O ambiente de teste desenha sem placa de vídeo, então os quadros por segundo medidos lá não valem para o i3.

1. `.\scripts\backup.ps1` antes de atualizar, e `.\scripts\verificar.ps1` no arquivo criado.
2. Recuperar os livros (README, "Livros"). `docker compose up -d --build --wait` e abrir a campanha: fichas, cenas e mapas iguais.
3. 3D no modo Leve com a tela dos jogadores aberta no ultrawide: arrastar, girar e atacar sem travar. Se travar, usar 2D.
4. `.\scripts\agendar.ps1`, e no dia seguinte `.\scripts\agendar.ps1 -Estado`. Depois, `.\scripts\restaurar.ps1` com um backup de teste.
5. Uma hora de jogo de verdade, com o Gerenciador de Tarefas aberto na memória.
