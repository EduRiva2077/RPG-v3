# Homologação da v0.1.0

O que foi executado em um ambiente Linux de teste, em um banco separado, e o que ainda depende do computador do Mestre.

## Executado e aprovado
- Backend: 148 testes, com os livros na pasta; sem eles, como na CI, 70 são pulados, em H2 e em PostgreSQL 17 com as migrations. Frontend: 37 testes.
- Sessão no navegador (`scripts/ci/sessao.mjs`): campanha, cena, bestiário, iniciativa, ataque, desfazer, Oráculo, queda a 0 PV, cura, mochila,
  turnos, puzzle, névoa e tela dos jogadores, sem erro no console.
- Backup, dados apagados, restauração e recusa de um backup cortado.
- Porta 4201: mostra a cena e recusa mesa, fichas e comandos.
- Trocar de 2D para 3D 16 vezes: um contexto WebGL vivo e memória estável.

## Falta executar no computador do Mestre
O ambiente de teste desenha sem placa de vídeo, então os quadros por segundo medidos lá não valem para o i3.

1. `.\scripts\backup.ps1` antes de atualizar, e `.\scripts\verificar.ps1` no arquivo criado.
2. Recuperar os livros (README, "Livros"). `docker compose up -d --build --wait` e abrir a campanha: fichas, cenas e mapas iguais.
3. 3D no modo Leve com a tela dos jogadores aberta no ultrawide: arrastar, girar e atacar sem travar. Se travar, usar 2D.
4. `.\scripts\agendar.ps1`, e no dia seguinte `.\scripts\agendar.ps1 -Estado`. Depois, `.\scripts\restaurar.ps1` com um backup de teste.
5. Uma hora de jogo de verdade, com o Gerenciador de Tarefas aberto na memória.
