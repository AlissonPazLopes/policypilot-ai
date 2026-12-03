# Manual de Acesso VPN, Segurança de Credenciais e SLAs de TI

- **Departamento:** `TI`
- **Código do Documento:** `MAN-TI-2026-02`
- **Vigência:** A partir de 01/01/2026
- **Público-alvo:** Todos os colaboradores com acesso a sistemas internos e nuvem

---

## 1. Acesso à VPN Corporativa (WireGuard / SSO)

1.1. O acesso a ambientes internos de homologação, bancos administrativos e ferramentas financeiras exige conexão ativa à **VPN Corporativa**.  
1.2. Para configurar a VPN pela primeira vez:
1. Instale o cliente corporativo homologado via **Portal Self-Service de TI**;
2. Autentique-se utilizando o **SSO corporativo (Keycloak)** com seu e-mail `@policypilot.local`;
3. Aprove o desafio de **MFA (Autenticação Multifator)** no aplicativo autenticador.

1.3. Caso você tenha **trocado de celular** e perdido acesso ao token MFA, **não tente múltiplas autenticações seguidas** (após 5 tentativas incorretas a conta sofre bloqueio preventivo de 15 minutos). Abra imediatamente um chamado para o departamento **`TI`** com prioridade **`HIGH`** solicitando *"Reset de MFA"*.

---

## 2. Política de Senhas e Bloqueio de Sessão

2.1. Senhas corporativas devem ter no mínimo **14 caracteres**, combinando letras maiúsculas, minúsculas, números e símbolos, sem reutilização das últimas **6 senhas**.  
2.2. É obrigatório configurar bloqueio automático de tela após **5 minutos de inatividade** em notebooks corporativos.  
2.3. É estritamente proibido compartilhar tokens pessoais, chaves de API (`GEMINI_API_KEY`, credenciais AWS) ou exportar bases de clientes para máquinas pessoais.

---

## 3. Classificação de Severidade e SLAs de Chamados (`TI`)

| Prioridade | Descrição / Impacto | SLA de Primeira Resposta | SLA de Resolução Alvo |
|---|---|---|---|
| `CRITICAL` | Sistema produtivo fora do ar ou incidente de segurança/vazamento | **15 minutos** | **4 horas** |
| `HIGH` | Colaborador totalmente bloqueado de trabalhar (VPN, MFA, notebook inoperante) | **1 hora** | **8 horas úteis** |
| `MEDIUM` | Degradação parcial ou solicitação de acesso a novo repositório/sistema | **4 horas úteis** | **2 dias úteis** |
| `LOW` | Dúvidas gerais, solicitação de periféricos não urgentes | **1 dia útil** | **5 dias úteis** |

---

## 4. Solicitação de Acessos e Softwares

4.1. Pedidos de acesso a repositórios GitHub, bancos de dados de leitura ou ferramentas SaaS exigem aprovação do gestor direto no chamado.  
4.2. Todo chamado técnico aberto pelo Copiloto (`PolicyPilot AI`) recebe um protocolo no formato **`PP-XXXX`** e entra automaticamente na fila do departamento correspondente.
