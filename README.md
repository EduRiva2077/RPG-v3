# TEBM V3 — The Elden BloodMoon

> Tabuleiro tático digital para D&D. Limpo, rápido, focado em combate presencial.

## Stack

| Camada     | Tecnologia                      |
|------------|---------------------------------|
| Frontend   | Angular 19.2 (SPA, SCSS)        |
| Mesa 3D    | Three.js (MIT), sob demanda     |
| Backend    | Spring Boot 3.4 / Java 21       |
| Banco      | PostgreSQL 17                   |
| Migrations | Flyway                          |
| Infra      | Docker Compose                  |

## Subir tudo

```bash
cp .env.example .env   # apenas na primeira vez
docker compose up --build
```

- Frontend: http://localhost:4200  
- Backend:  http://localhost:8080  
- Estado:   http://localhost:4200/api/health (`UP`: dá para jogar; `oracle: LOADING`: só o Oráculo ainda lê os livros)  

### Computador modesto (i3 de 6ª geração, 8 GB)

- Use `--build` só na primeira vez e depois de atualizar o código. No dia do jogo, basta `docker compose up -d`.
- No Windows, limite a memória do Docker: crie o arquivo `.wslconfig` na sua pasta de usuário (`C:\Users\voce`) com o texto abaixo e
  rode `wsl --shutdown` antes de abrir o Docker Desktop. O limite vale para tudo que usa o WSL.

  ```ini
  [wsl2]
  memory=3GB
  swap=2GB
  ```

- Se a montagem ficar sem memória, faça uma parte por vez: `docker compose build backend` e depois `docker compose build frontend`.
- O Java usa até 256 MB, com folga: em uma cena com 50 tokens e 150 objetos, ele manteve cerca de 60 MB ocupados. Para mudar, defina
  `JAVA_HEAP` no `.env`. `node scripts/ci/carga.mjs http://localhost:4200` repete a medição em uma campanha que ele apaga no fim.
- Deixe **Leve** ligado. Se o 3D ainda pesar, o botão **3D** troca para a vista de cima, em 2D.

## Usar a mesa

1. Crie uma campanha e uma cena (piso pronto ou imagem de mapa). Na lista inicial, **Editar** troca o nome da campanha
   e liga a regra opcional de Deuses e Divindades; **Excluir** apaga ela com cenas, fichas e forja, depois de confirmar.
2. Na campanha, crie as fichas em **Personagens** e, se quiser, conteúdo próprio na **Forja**.
3. No **modo Mestre**, coloque os personagens no mapa e os inimigos do Manual dos Monstros.
4. Em **Névoa**, cubra o mapa, revele aos poucos e marque terreno difícil arrastando o pincel.
   Em **Cenário**, erga paredes e coloque portas, tochas, árvores, móveis e ruínas. Parede e porta fechada impedem
   passagem e visão; durante o jogo, clique na porta para abrir.
5. **Iniciar combate** pede a iniciativa rolada nos dados físicos e passa para o **modo Jogar**.
6. **Ação** conduz ataques e magias: escolha, clique no alvo ou na área, digite os dados. O sistema confere
   alcance, vantagem, cobertura, CA, resistências, espaços de magia e concentração.
7. **Encerrar** o combate divide o XP dos derrotados entre as fichas; quem alcança o próximo nível sobe pela ficha.
   Entregou errado? **XP entregue**, no modo Mestre, desfaz a última entrega.
8. **Puzzles** prepara e conduz os desafios da cena, e **Jogadores** controla a câmera e os cartões da tela deles.
9. **Oráculo** procura nos livros com a página e guarda as decisões do Mestre para a campanha.
   É uma busca no texto, não uma IA: quando não acha, diz que não achou.

| Atalho   | O que faz                    | Atalho   | O que faz                      |
|----------|------------------------------|----------|--------------------------------|
| `Espaço` | Alterna Mestre/Jogar         | `F`      | Névoa e terreno                |
| `Ctrl+Z` | Desfaz a última ação         | `O`      | Oráculo                        |
| `Esc`    | Cancela o que está em curso  | `Delete` | Remove o token ou o objeto     |
| `Q` `E`  | Giram a câmera               | `R`      | Gira o objeto do cenário       |

### Mesa em 3D

Arraste o piso para andar pelo mapa, use a roda para aproximar e o botão direito para girar e inclinar a câmera.
**Ver tudo** volta ao enquadramento. O botão **3D/2D** troca para a vista de cima, inclusive na tela dos jogadores
aberta no mesmo navegador; sem WebGL, o sistema passa sozinho para o 2D.

**Leve** simplifica luz, sombra e resolução e só redesenha quando algo muda. Vem ligado em placa de vídeo integrada (Intel HD,
por exemplo) e liga sozinho se a placa não acompanhar o completo; o botão troca e guarda a escolha no navegador. No leve, chamas
e névoa ficam paradas, e a câmera dos jogadores descansa entre um plano e outro.

As miniaturas e objetos são montados por código em `frontend/src/app/features/table/stage/`, sem modelos de terceiros:
- **Personagens com ficha** mostram a raça, a classe, a armadura, o escudo e a primeira arma da lista. Com raça "Outra", vale o
  que estiver escrito no antecedente.
- **Criaturas** ganham o corpo pelo nome ("Aranha", "Dragão Vermelho", "Orc arqueiro"). Para uma inventada, escolha o brasão.
- **Cenário:** cada árvore, pedra, estátua, barril etc. sorteia uma variação ao ser colocado e fica com ela.
- Um **retrato enviado** vira um cartão em pé.

Ataques, magias e poderes são encenados na mesa e na tela dos jogadores: investida e golpe, flecha, esquiva quando
erra, projéteis, raios, explosões na área exata da magia e cura, com cores pelo tipo de dano. O dano e a queda só
aparecem quando o golpe chega. Quem ataca oculto ou na névoa não é revelado aos jogadores, e quem usa "reduzir
movimento" no sistema vê só o resultado.

### Notebook com monitor ultrawide

1. Deixe o monitor em **estender** (não duplicar).
2. Na mesa, abra **Jogadores**, clique em **Mostrar esta cena**, arraste a janela nova para o monitor e clique em **Tela cheia**.

Essa janela acompanha sozinha a cena que o Mestre mostrar e esconde tokens ocultos, o que está na névoa e os PV
dos inimigos. Em 21:9 ou mais, a ordem de turnos e o grupo ficam nas laterais do mapa.

### Câmera dos jogadores

No 3D, a tela dos jogadores se dirige sozinha. Em **Jogadores**, o Mestre escolhe:
- **Automática:** no combate, segue quem tem a vez, alterna os planos e aproxima nos golpes; fora dele, passeia pelo grupo.
- **Seguir o turno:** fica em quem tem a vez, sem trocar de plano.
- **Mapa inteiro:** parada, mostrando tudo.
- **Mostrar daqui:** repete o ângulo que o Mestre está vendo.

Arrastar o mouse ou usar a roda nessa tela gira e aproxima; depois de 20 segundos sem uso, a câmera volta ao automático.
Quem usa "reduzir movimento" no sistema vê cortes no lugar dos deslizes. Em 2D, a tela mostra sempre o mapa inteiro.

O **cartão** põe um título e um texto na frente dos jogadores: uma carta, um aviso ou, pela mochila, um item achado.

### Puzzles

Quatro tipos: **enigma** (resposta falada), **fechadura com combinação**, **sequência** de peças e **painel de luzes**. Cada um pode ter
imagem, dicas com CD, limite de erros, consequência, recompensa e uma porta do cenário que se abre ao resolver. Os jogadores
só veem o puzzle quando o Mestre mostra, nunca a solução. **Dar como resolvido** aceita outra saída, e **Desfazer** vale aqui também.

Continua com o Mestre: rolar o teste de cada dica e aplicar a consequência (dano, condição), que aparece como lembrete.

### Fichas

A ficha pertence à campanha, não à cena: PV, chi e espaços de magia acompanham o personagem de um mapa para outro.
O backend calcula CA, deslocamento, perícias, ataques e CD, e recusa arma, armadura ou magia que a classe não usa.
Em **Exceções** ficam as liberações por raça, talento ou decisão do Mestre.

Em combate, quem tem ficha gasta ação, ação bônus e reação: Ataque Extra, Artes Marciais, Rajada de Golpes, segunda
arma, Ação Ardilosa e tempo de conjuração. Criaturas sem ficha não são cobradas.

O **inventário** busca os itens do livro e os da forja. Armadura, escudo, armas e bônus de itens equipados entram na conta sozinhos;
o sistema confere sintonia (até 3), peso e o que não pode ser usado junto. Na mesa, **Mochila** abre o mesmo inventário para equipar,
entregar a um companheiro ou mostrar aos jogadores, e **Ação** usa poções e outros itens que se gastam. O efeito que só está no
texto do item continua com o Mestre.

### Conteúdo próprio

Itens, raças, classes, subclasses e antecedentes que não estão no livro nascem na **Forja** ou direto na ficha, em "Não está no
livro? Crie". Eles seguem o molde oficial: soma de aumentos da raça, dado de vida conforme a conjuração, uma resistência forte e
uma fraca, Ataque Extra a partir do 5º nível, limites de CA e de bônus. Uma característica pode conceder um poder da forja, com
usos e efeito na mesa. Editar na forja atualiza as fichas; apagar não tira a cópia de quem já usa. Cada ficha pode ter uma
classe própria.

### Criaturas do Manual dos Monstros

Ao entrar no mapa pelo bestiário, a criatura traz em **Ação** os poderes do bloco dela: sopros e outros usos que recarregam no
d6 (**Recarregou** devolve o uso), usos por dia, efeitos que acompanham um golpe (veneno, paralisia), resistência lendária,
ações lendárias, que voltam no começo do turno dela, e magias com os espaços e a CD do livro. O texto original aparece junto
para o que o sistema não resolve. Acertou um golpe com veneno ou
paralisia? O painel já oferece resolver o efeito no mesmo alvo. Para uma criatura que estava no mapa sem poderes, use
**Trazer poderes do livro** em **Ação**.

### Deuses e Divindades (regra da casa)

Vem desligada. Em **Editar**, na lista de campanhas, marque **Usar Deuses e Divindades**. A ficha do personagem e a das criaturas
ganham o **Posto Divino** (0 a 20) e os talentos divinos, com os pré-requisitos conferidos. O backend calcula proficiência, CA,
deslocamento, PV, defesas, regeneração, CD, Aura Divina e Ações Divinas. No posto 16 ou mais, o d20 vale no mínimo 10 e o dano é
sempre o máximo. O Oráculo só consulta o suplemento nas campanhas que o usam.

Continua com o Mestre: domínios e portfólios, sentidos e comunicação remotos, várias concentrações ao mesmo tempo, os pontos
extras de habilidade e os talentos que só aparecem como texto. Em criaturas, confira os 20 níveis de classe que alguns
talentos pedem. O posto não muda o dano dos ataques prontos do bloco.

### Regras

Ao iniciar, o backend lê os textos da pasta `livros`: magias, monstros, armas e o Livro do Jogador em seções.
O sistema aplica resistências, imunidades e vulnerabilidades, exaustão, efeitos temporários (fúria, bênção…),
multiclasse e os poderes de classe e subclasse com seus usos por descanso. Em cada caso o Mestre pode trocar o
resultado: defesas do alvo, vantagem, cobertura, usos gastos e efeitos ativos.

Continua com o Mestre: o texto livre de magias e de vários poderes (o sistema conta o uso e mostra um lembrete),
formas animais (entram como PV temporários), cobertura dada por objetos e paredes no caminho de magias de área.
Também: o bônus da cobertura na resistência de Destreza, espremer-se em espaço apertado, de quem vem o medo do amedrontado (o sistema
sempre dá a desvantagem; troque em **Vantagem** quando a fonte não estiver à vista) e um teste de concentração por fonte de dano (o
sistema guarda só o de CD mais alta). Os testes em `backend/src/test/java/com/tebm/v3/rules` citam a página do livro de cada regra.

## Livros

Os textos dos livros não fazem parte do repositório: ficam na pasta `livros`, só no computador do Mestre. Sem eles a mesa abre e avisa,
mas magias, bestiário, itens e Oráculo ficam vazios.

**Quem já usava a mesa:** o `git pull` desta versão tira os livros da pasta antiga. Recupere-os no PowerShell, na pasta do projeto:

```powershell
git archive --format=zip -o livros.zip 747628b:docs/rules source content
Expand-Archive livros.zip -DestinationPath livros -Force
```

Guarde uma cópia da pasta `livros` fora do projeto: o backup da mesa não a inclui.

## Outros aparelhos na rede

Por padrão, tudo atende só no computador do Mestre, inclusive o banco. Para liberar, crie o `.env` e rode `docker compose up -d`:

- **Tela dos jogadores em uma TV ou celular:** `JOGADORES_HOST=0.0.0.0` e abra `http://IP-DO-NOTEBOOK:4201`. Essa porta só mostra a cena
  escolhida pelo Mestre: não tem mesa, fichas nem comandos.
- **Mesa do Mestre em outro aparelho:** `MESA_HOST=0.0.0.0` e o endereço em `ALLOWED_ORIGINS`
  (ex.: `ALLOWED_ORIGINS=http://localhost:4200,http://192.168.0.10:4200`).

> Não há login: quem alcança a porta 4200 pode editar a mesa. Abra-a só em rede de confiança.
>
> A névoa esconde o mapa na tela, mas a imagem enviada chega inteira ao aparelho: quem souber mexer nas ferramentas do navegador
> consegue vê-la.

## Backup e restauração

Campanhas, fichas, Crônica, forja, puzzles e imagens moram em volumes do Docker. O backup os guarda em um `.zip` fora dele, em
`TEBM-Backups`, na sua pasta de usuário. No PowerShell, na pasta do projeto, com a mesa no ar:

```powershell
# Agora. A mesa pode continuar aberta.
powershell -ExecutionPolicy Bypass -File scripts\backup.ps1

# Todo dia às 23:00 (ou ao ligar o computador, se estava desligado), guardando os 15 últimos
powershell -ExecutionPolicy Bypass -File scripts\agendar.ps1 -Horario 23:00 -Manter 15
# Quando rodou pela última vez e se deu certo
powershell -ExecutionPolicy Bypass -File scripts\agendar.ps1 -Estado
powershell -ExecutionPolicy Bypass -File scripts\agendar.ps1 -Remover

# Conferir um arquivo sem mexer na mesa
powershell -ExecutionPolicy Bypass -File scripts\verificar.ps1 "$HOME\TEBM-Backups\tebm-20270101-230000.zip"

# Trocar os dados da mesa pelos do backup
powershell -ExecutionPolicy Bypass -File scripts\restaurar.ps1 "$HOME\TEBM-Backups\tebm-20270101-230000.zip"
```

- Todo backup é restaurado em um banco temporário antes de ser dado como pronto, e leva a versão do banco e o SHA-256 de cada arquivo.
- **Restaurar** pede para escrever `RESTAURAR` e antes guarda o que existe agora em um arquivo `-antes-de-restaurar`, que a limpeza
  automática nunca apaga. Se o sistema não iniciar com os dados restaurados, a troca é desfeita.
- Backup de uma versão anterior serve: o sistema atualiza o banco ao iniciar. De uma versão mais nova, é recusado.
- Para outra pasta, use `-Destino D:\Backups` ou defina `TEBM_BACKUP_DIR`. Um pendrive ou outra máquina protege também contra a
  perda do notebook.
- **`-incompleto` no nome** quer dizer que alguma imagem do banco falta ou está cortada no disco. O arquivo serve para recuperar o
  resto e nunca faz apagar um backup completo. Envie a imagem de novo na mesa, e o próximo sai completo.
- **Caiu a luz no meio de uma restauração?** Os dados de antes continuam guardados. Rode `scripts\restaurar.ps1 -Recuperar`.
- Backup, conferência e restauração não rodam ao mesmo tempo: o segundo espera um minuto e desiste com aviso. Com o Docker
  desligado, o backup agendado falha e fica anotado; `-Estado` mostra.
- Restaure só arquivos feitos por você: a conferência prova que o arquivo está inteiro, não quem o fez.
- Os livros não entram no backup. Copie a pasta `livros` à parte.
- Faça um backup antes de atualizar o sistema.

## Parar

```bash
docker compose down
```

> `docker compose down -v` **apaga todas as campanhas e imagens**, sem volta. Para recomeçar do zero, faça um backup antes.

## Desenvolvimento local (sem Docker)

### Backend

```bash
cd backend
mvn spring-boot:run
```

> Requer PostgreSQL local ou `docker compose up database`.

### Frontend

```bash
cd frontend
npm install
npm run dev
npx ng test --watch=false --browsers=ChromeHeadless3d   # testa também o 3D, sem placa de vídeo
```

### Testes e CI

Cada pull request roda em `.github/workflows/ci.yml`: backend em H2 e em PostgreSQL com as migrations reais, tipos, build e testes do
frontend com o 3D, e a mesa inteira no Docker (instalação limpa, reinício, backup e restauração, atualização da versão anterior).

```bash
cd backend && mvn test
# Uma mesa de laboratório em http://localhost:14200, com nomes e volumes próprios: não toca na de verdade
docker compose -p tebm-lab -f compose.yaml -f scripts/ci/compose.lab.yaml up -d --build --wait
node scripts/ci/smoke.mjs create http://localhost:14200 estado.json
node scripts/ci/smoke.mjs check  http://localhost:14200 estado.json
# Uma sessão inteira no navegador; precisa de playwright-core (veja o começo do arquivo)
node scripts/ci/sessao.mjs   http://localhost:14200
```

## Documentação

- [`docs/TEBM_V3_BOOTSTRAP.md`](docs/TEBM_V3_BOOTSTRAP.md) — Visão de produto e arquitetura
- [`docs/rules/README.md`](docs/rules/README.md) — Pacote de regras
- [`docs/rules/INTEGRATION.md`](docs/rules/INTEGRATION.md) — Integração do motor de regras
