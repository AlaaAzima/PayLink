# PayLink Deployment Options Comparison

**Date:** 2026-12-18  
**Estimate Basis:** Approximate monthly USD estimates (US East / EU West public cloud reference tiers as of Q4 2026; exact billing varies by traffic, storage IOPS, and region).

---

## 1. Deployment Topologies Compared

1. **Option 1 — Local Docker Compose (`docker-compose.yml`):**
   - Runs `paylink-sqlserver` (SQL Server 2022), `paylink-rabbitmq` (RabbitMQ 3.13 Management), three mock billers (`8091–8093`), and `paylink-backend` (`8080`) on one host via GitHub self-hosted runner or developer workstation.
2. **Option 2 — Cloud Virtual Machine (e.g., AWS EC2 / Azure VM / DigitalOcean Droplet):**
   - Single Linux VM (`4 vCPU`, `8–16 GB RAM`, `100 GB SSD`, e.g., AWS `t3.large`/`t3.xlarge` or Azure `B4ms`) running Docker Compose + Caddy/Nginx TLS reverse proxy, or pairing a smaller VM with managed SQL Server.
3. **Option 3 — Cloud Managed Container Service (e.g., Azure Container Apps / AWS ECS Fargate + Azure SQL / RDS + Amazon MQ):**
   - Stateless `paylink-backend` container replicas auto-scaling behind a managed HTTPS load balancer, backed by Managed SQL Database and Managed RabbitMQ (or Azure Service Bus / Amazon MQ) in Multi-AZ deployment.

---

## 2. Side-by-Side Comparison

| Dimension | Local Docker Compose | Cloud Option A: Virtual Machine | Cloud Option B: Managed Container Service |
| :--- | :--- | :--- | :--- |
| **Estimated Monthly Cost *(Approx.)*** | **\$0/mo** cloud spend (uses existing team laptop / lab machine electricity & hardware) | **~\$80–\$160/mo** (e.g., 4 vCPU / 16 GB RAM VM + 100 GB block volume + snapshot backups; *approx.*) | **~\$250–\$550+/mo** (2+ Fargate/Container Apps instances + Multi-AZ RDS SQL Server/Azure SQL + Managed RabbitMQ + ALB; *approx.*) |
| **Scalability** | Fixed to single laptop CPU/RAM; zero horizontal scaling | Vertical scaling only (resize VM + brief reboot downtime); cannot horizontally scale single-node Compose easily | Elastic horizontal auto-scaling of stateless `paylink-backend` tasks (CPU/RPS rules) + vertical/read-replica DB scaling |
| **Availability & Resilience** | **Single point of failure**; stops when laptop sleeps, reboots, or loses Wi-Fi | **Single VM SPOF** unless scripted snapshots/multi-node clustering; ~99.5%–99.9% SLA on host hardware | **High Availability (99.95%+ Multi-AZ)** with rolling zero-downtime deployments and managed automated failovers |
| **Operational Complexity** | **Low** (`docker compose up --build` — 2 commands) | **Medium** (OS patching, firewall/UFW, TLS certificates, manual Docker log rotation & cron DB backups) | **Medium–High initially / Low steady-state** (requires IaC/IAM/VPC setup, then OS & broker patching are managed) |
| **Security Considerations** | Dev-only credentials in `docker-compose.yml`; plain HTTP on `localhost:8080`; no WAF or KMS | Must harden SSH keys, security groups, TLS termination, fail2ban, and externalize secrets out of `.env` files | Managed IAM roles, KMS/Key Vault secret injection, private VPC subnets for SQL Server & RabbitMQ, WAF + TLS at ingress |
| **Main Risks** | Hardware crash/disk failure loses local SQL data volume (`master`); cannot handle real Egyptian peak traffic | Unpatched OS vulnerabilities, full disk from container logs/WAL growth, and downtime during vertical resizes | Cloud bill shock if SQL Server license/DTUs or NAT traffic spike; cold-start / misconfigured VPC network policies |
| **Suitability for PayLink** | **Ideal for Phase 2 university demo, integration dev & CI lab grading** | **Best pragmatic step for an early MVP / pilot** before traffic justifies managed enterprise DB pricing | **Required target for production fintech scale** (`100+ TPS`, regulatory audit & SLA obligations) |

---

## 3. Justified Recommendation for PayLink

- **For Current Phase 2 Submission & Evaluation:** **Local Docker Compose** is the right choice. It strictly matches the Student Brief (`docker compose up --build` running all 6 services including SQL Server 2022, RabbitMQ, and mock billers), incurs zero cloud cost, and integrates directly with `.github/workflows/deploy-local.yml`.
- **For Production Launch in Egypt:** **Managed Container Service + Managed SQL Database + Managed RabbitMQ** (Cloud Option B) is recommended because PayLink handles real customer wallet funds (`EGP`), requires Multi-AZ uptime on utility peak days (start/end of month), needs rolling zero-downtime deploys without dropping `SentToBiller` callbacks, and relies on secrets management + private networking for compliance. If budget is constrained during an early controlled pilot, **Option A (Hardened Cloud VM with automated encrypted off-VM SQL backups)** serves as a practical bridge.
