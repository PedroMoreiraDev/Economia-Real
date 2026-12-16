# Economia Real — Plataforma de Gestão Financeira Pessoal com Inteligência Artificial

**Produção:** [https://economia-real.ia.br](https://economia-real.ia.br)

Plataforma moderna, intuitiva e segura para gestão financeira pessoal: controle de receitas e despesas, importação e conciliação bancária (**OFX, CSV, Excel e PDF**), visão por **Vencimento da Fatura** ou **Data do Gasto**, projeção automática de parcelas futuras, lançamento por voz/texto com IA, despesas fixas recorrentes, **Detetive de Economia**, **Simulador "E se...?"**, **Cofres & Metas de Patrimônio** e retrospectiva mensal (**Seu Mês em Revista**).

---

## 1. Visão Geral do Produto

O objetivo do **Economia Real** é entregar clareza total sobre a saúde financeira pessoal com o menor atrito possível:

- **Precisão Contábil Determinística:** Todos os cálculos de saldos, parcelas, juros, orçamentos e consolidações são processados exclusivamente no backend com `BigDecimal` (escala 2 e arredondamento `RoundingMode.HALF_EVEN`), garantindo exatidão ao centavo e prevenção contra dupla contagem de faturas.
- **Inteligência Artificial Auxiliar e Segura:** Lançamento por voz ou texto natural (Google Gemini com fallback determinístico offline), classificação inteligente de estabelecimentos com aprendizado do histórico do usuário e sugestão proporcional de orçamentos com travas individuais.
- **Privacidade Blindada & LGPD:** Criptografia em nível de campo no banco de dados (AES-256-GCM com IV aleatório em descrições e anotações sensíveis), isolamento estrito por usuário (Anti-IDOR), zero solicitação de senhas bancárias e Direito ao Esquecimento (`DELETE /api/v1/auth/me`).
- **Pronto para Produção:** Deploy contínuo em nuvem (**Vercel** + **Render** + **Supabase PostgreSQL**), suporte completo a **Docker Compose** multi-stage e pipeline de **CI/CD** no GitHub Actions.

---

## 2. Stack Tecnológica

### Backend
- **Linguagem & Plataforma:** Java 21 LTS.
- **Framework Principal:** Spring Boot 3.3.5.
- **Arquitetura:** Monólito Modular com Clean Architecture e DDD pragmático.
- **Build & Dependências:** Apache Maven 3.9 (`mvn` em Linux/CI e `mvnw.cmd` no Windows local).
- **Persistência & Migrações:** PostgreSQL 16+ (Supabase em produção) com migrações versionadas via Flyway (`V1` a `V12`) e banco H2 em memória no perfil `dev`.
- **Segurança:** Spring Security stateless com JWT + Refresh Token, CAPTCHA visual assinado (`HMAC-SHA256`), Rate Limiting, hashing BCrypt, criptografia em repouso em nível de campo (`AES-256-GCM`), cabeçalhos de proteção HTTP e conformidade LGPD.
- **Documentação & Observabilidade:** OpenAPI 3.0 / Swagger UI (`/swagger-ui.html`), Spring Boot Actuator (`/actuator/health`) e rastreabilidade via `X-Correlation-ID` no MDC.
- **Qualidade & Testes:** **231 testes automatizados** (JUnit 5, Mockito, AssertJ e MockMvc).

### Frontend
- **Biblioteca Base:** React 18 com TypeScript em modo estrito (`strict: true`).
- **Build, Estado & Roteamento:** Vite 5, TanStack Query v5 e React Router v7.
- **Design & Estilização:** Tailwind CSS com paleta Fintech própria (Off-white `#E8E4D9`, Verde Escuro `#102D25`/`#1C4939` e Dourado `#D4A94F`), suporte a **Modo Claro/Escuro** e **Modo Privacidade** (ocultação de valores).
- **Ícones & Áudio:** Lucide React e Web Audio API (gravação de voz nativa no navegador).
- **Testes:** Vitest + Testing Library (**7 testes unitários** de formatação/moeda).
- **Hospedagem & Servidor:** Vercel (`frontend/vercel.json`) em nuvem e Nginx 1.25 Alpine (`frontend/Dockerfile`) para deploy self-hosted.

### Infraestrutura & DevOps
- **Cloud (Produção):** Frontend na Vercel, Backend Docker no Render (`render.yaml`) e Banco PostgreSQL gerenciado no Supabase.
- **Self-Hosted / Local:** `docker-compose.prod.yml` (PostgreSQL 16 + Backend Spring Boot + Frontend Nginx).
- **CI/CD:** Pipeline automatizado no GitHub Actions (`.github/workflows/ci.yml`).

---

## 3. Como Executar o Projeto

### 3.1. Variáveis de Ambiente

Copie o arquivo de exemplo e preencha suas chaves locais quando necessário:

```bash
cp .env.example .env
```

### 3.2. Modo Produção com Docker

Para subir a stack completa (PostgreSQL 16 + Backend + Frontend Nginx):

**No Windows:**
Execute [iniciar-producao.bat](iniciar-producao.bat) ou via terminal:
```powershell
.\iniciar-producao.bat
```

**No Linux / macOS ou via Docker Compose:**
```bash
docker compose -f docker-compose.prod.yml up --build -d
```

- **Frontend SPA (Nginx):** `http://localhost`
- **Backend REST API:** `http://localhost:8080/actuator/health`
- **Documentação Swagger:** `http://localhost:8080/swagger-ui.html`
- **Banco PostgreSQL:** `localhost:5432`

---

### 3.3. Modo Desenvolvimento Local (Sem Docker)

O perfil `dev` utiliza H2 em memória em modo compatível com PostgreSQL, permitindo desenvolvimento imediato sem banco externo:

**1. Backend:**
Execute [iniciar-backend.bat](iniciar-backend.bat) ou:
```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

**2. Frontend:**
Execute [iniciar-frontend.bat](iniciar-frontend.bat) ou:
```bash
cd frontend
npm install
npm run dev
```

- A aplicação ficará disponível em `http://localhost:5173`.

---

### 3.4. Execução de Testes e Validação

**Backend (231 testes):**
```bash
cd backend
mvn clean test -B
# No Windows com atalho local:
.\mvnw.cmd test
```

**Frontend (TypeScript + Build + Vitest):**
```bash
cd frontend
npm run build
npm test
```

---

## 4. Funcionalidades Entregues

1. **Identidade, Segurança e Privacidade (LGPD):**
   - Cadastro com verificação de e-mail, login com CAPTCHA assinado, recuperação de senha, JWT + Refresh Token e exclusão definitiva de conta (`DELETE /api/v1/auth/me`).
   - Criptografia em nível de campo no banco de dados e isolamento total por usuário.
2. **Importação e Conciliação Bancária Multi-Formato:**
   - Suporte a **OFX, CSV, Excel (`.xlsx`/`.xls`) e PDF** com deduplicação por FITID/assinatura, detecção automática da data de vencimento da fatura, reconciliação de estornos e **projeção automática de parcelas futuras (`X/Y`)**.
   - Alternância global entre **Vencimento da Fatura (padrão)** e **Data do Gasto** na barra de período.
3. **Extrato de Movimentações Inteligente:**
   - Edição inline de **categoria, data e valor** direto na tabela, busca textual, filtros por tipo/categoria/`⚠️ sem categoria`, criação rápida de categorias personalizadas e **ações em massa** (recategorizar ou excluir em lote).
4. **Inteligência Artificial (Voz, Texto e Classificação):**
   - Lançamento rápido por voz ou texto natural (Google Gemini com fallback determinístico) e classificador de estabelecimentos com aprendizado contínuo do histórico do usuário.
5. **Planejamento, Teto Global e Orçamentos com IA:**
   - Teto mensal sincronizado com meta de economia e projeção de juros compostos (10,5% a.a.) + renda passiva estimada.
   - Distribuição proporcional de tetos por categoria com **travas individuais** e alertas preventivos automáticos.
6. **Painel Analítico Avançado (`Gráficos & Orçamento`):**
   - **Ritmo de Gastos (Burn Rate)** com projeção de fim de mês e marcador do dia atual.
   - **Evolução Financeira Mensal**, **Gráfico Donut interativo com drilldown** e **Regra 50 / 30 / 20**.
   - **Detetive de Economia & Simulador de Sobra Real** (identifica vazamentos de delivery, assinaturas e micro-gastos e simula cortes reais).
   - **Simulador de "E se...?"** (cenários de 1 a 30 anos em juros compostos) e retrospectiva **`Seu Mês em Revista`** (Monthly Wrapped).
7. **Despesas Fixas & Recorrentes:**
   - Controle de contas fixas pagas/pendentes com **replicação automática por vários meses futuros**.
8. **Cofres & Metas de Economia:**
   - Metas de patrimônio (ex.: Reserva de Emergência) com aportes, resgates, prazo e criação direta a partir das simulações.
9. **Produtividade, UX e Exportação:**
   - Exportação contábil em CSV (`UTF-8 BOM`) pronta para Excel, **Guia Interativo do App (10 passos)**, Modo Privacidade e Modo Escuro/Claro.

---

## 5. Estrutura do Repositório

```text
├── .agents/                               # Regras, memória e skills especializadas de engenharia
├── .github/workflows/                     # Pipeline de CI/CD automatizado no GitHub Actions
│   └── ci.yml                             # Testes backend, build frontend e validação Docker Compose
├── backend/                               # Aplicação Spring Boot (Java 21 LTS)
│   ├── Dockerfile                         # Build multi-stage (Maven -> Eclipse Temurin 21 JRE)
│   ├── pom.xml                            # Dependências e configuração Maven
│   ├── src/main/java/                     # Camadas de aplicação, domínio, infraestrutura e apresentação
│   ├── src/main/resources/db/migration/   # Migrações Flyway versionadas (V1 a V12)
│   └── src/test/java/                     # 231 testes automatizados (JUnit 5 + Mockito + MockMvc)
├── frontend/                              # SPA React 18 + TypeScript + Vite + Tailwind CSS
│   ├── Dockerfile                         # Build multi-stage (Node -> Nginx Alpine)
│   ├── index.html                         # SEO, Open Graph, JSON-LD e entrada da SPA
│   ├── nginx.conf                         # Configuração SPA e proxy reverso
│   ├── vercel.json                        # Rewrites e cabeçalhos de segurança na Vercel
│   └── src/                               # Componentes, serviços de API, contextos, tipos e testes
├── docs/                                  # Documentação permanente de engenharia
│   ├── architecture/                      # Arquitetura, ADRs, convenções de API e modelo de dados
│   ├── development/                       # Workflow, roadmap e status do projeto
│   ├── product/                           # Requisitos funcionais e glossário de domínio
│   ├── quality/                           # Estratégia de testes
│   └── security/                          # Segurança, privacidade e LGPD
├── docker-compose.prod.yml                # Orquestração completa para ambiente de produção
├── docker-compose.yml                     # Infraestrutura de banco de dados para desenvolvimento
├── render.yaml                            # Blueprint de deploy do backend no Render
├── AGENTS.md                              # Diretrizes operacionais e invariantes do repositório
├── DESIGN.md                              # Especificação do sistema de design
└── README.md                              # Este documento
```

---

## 6. Documentação de Referência

- [Instruções Globais do Repositório (AGENTS.md)](AGENTS.md)
- [Sistema de Design (DESIGN.md)](DESIGN.md)
- [Status Atual do Projeto](docs/development/PROJECT_STATUS.md)
- [Arquitetura de Software](docs/architecture/ARCHITECTURE.md)
- [Registro de Decisões Arquiteturais (ADRs)](docs/architecture/ARCHITECTURE_DECISION_RECORDS.md)
- [Modelo de Dados](docs/architecture/DATA_MODEL.md)
- [Convenções de API REST](docs/architecture/API_CONVENTIONS.md)
- [Requisitos de Produto](docs/product/PRODUCT_REQUIREMENTS.md)
- [Glossário de Domínio](docs/product/DOMAIN_GLOSSARY.md)
- [Estratégia de Testes](docs/quality/TEST_STRATEGY.md)
- [Segurança e Privacidade (LGPD)](docs/security/SECURITY_AND_PRIVACY.md)
