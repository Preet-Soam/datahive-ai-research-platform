# DataHive

DataHive is a Java web application for AI research teams. It brings projects, datasets, model-training runs, experiment tracking, and collaboration into one workspace. Administrators manage users, projects, compute/storage resources, and usage reports; researchers manage datasets, training, experiments, project collaboration, and profiles.

## What is implemented

DataHive now has two role-based workspaces and the main research workflow:

- Admins can create/edit/deactivate accounts, maintain compute/storage resource records, review projects, and see usage reports.
- Researchers can create and manage project workspaces, upload and profile CSV, TSV, JSON, JSON Lines, XLS, and XLSX files, manage project teams, and update their profile. DataHive detects these formats, normalizes tables for training, and infers column types.
- Researchers can train binary logistic-regression and multiclass-capable decision-tree classifiers on the local CPU. A detected OpenCL GPU can train binary logistic regression locally. Runs use a deterministic stratified 80/20 holdout and save progress, logs, accuracy, macro precision/recall/F1, configuration, and compute time.
- Researchers have a dedicated Research overview, a Data Model Lab with a real read-only sample preview and schema, and an Experiment area for run detail, evaluation evidence, reports, and comparisons. The Data Model Lab submits real local training runs to the same reproducible experiment pipeline.
- A live hardware panel reports CPU cores/load, system RAM use, JVM heap use, and detected OpenCL GPU details. Runs report throughput and model parameter counts. The site assistant answers product questions from a built-in local guide; it does not call an external AI service. Feedback and feature improvement ideas share one trackable Help desk category.
- A custom DataHive honeycomb mark and shared editorial interface tie the public site, sign-in, workspace, research, and model testing screens together.
- The public site includes Home, Platform, Help desk, Contact, and a Team Contributions page describing the four project members' areas of work.
- Role dashboards surface account/resource/project inventories for admins and dataset, training-job, collaboration, and profile summaries for researchers.
- Uploads and training durations feed the admin usage charts. Resource entries describe the local workspace; DataHive does not provision cloud compute or storage.
- Views use responsive JSP/HTML/CSS with small vanilla JavaScript interactions.

The current implementation notes and known limitations are in [ROADMAP.md](ROADMAP.md). A Maven WAR build has completed; automated tests were skipped and should be added before grading. Reviewers can browse the [public GitHub repository](https://github.com/Preet-Soam/datahive-ai-research-platform).

## Technology

- Java 21 source target
- Jakarta Servlet 6.0 / JSP 3.1
- Maven WAR packaging
- JDBC with H2 file database for local development
- HTML, CSS, and small vanilla JavaScript interactions

Deploy the WAR to Apache Tomcat 10.1 or another Servlet 6.0 compatible container. Tomcat 10.1 requires Java 11 or later.

## Prerequisites

- Windows 10 or 11, PowerShell, and an internet connection for first-time setup.
- No separate Java, Maven, or Tomcat installation is required on Windows. The launcher downloads Java 21, Apache Maven, and Apache Tomcat into the ignored `.tools/` folder and verifies the downloaded archives before installing them.

## Run locally

### Windows one-click setup

Double-click `manage-datahive.bat` and choose **Set up, build, run, and open DataHive** (or run `manage-datahive.bat start`). On first run it downloads Java 21, Apache Maven 3.10.2, and Apache Tomcat 10.1.62, verifies the archives, builds the WAR, deploys it to the bundled Tomcat, and starts the app. The launcher reads Tomcat's HTTP port, waits until DataHive responds, and opens the site in your default browser. If the app does not respond within 90 seconds, Tomcat stays running and the launcher prints the correct address to open manually. The first setup needs an internet connection and may take several minutes. Later runs reuse the downloaded tools. Downloads are stored in `.tools/` and are not added to Git.

Use **Stop DataHive** in the same menu to stop the local server. The launcher checks that Tomcat's configured HTTP port is free before replacing the deployed app.

### Manual setup on other platforms

Install JDK 21 or newer, Maven 3.9+, and Apache Tomcat 10.1+, then build the WAR from the project folder:

```sh
mvn clean package
```

Copy `target/datahive.war` into Tomcat's `webapps` folder, start Tomcat, and open `http://localhost:8080/datahive/`.

For a fresh local database, sign in with one of the demonstration accounts:

| Role | Email | Password |
|---|---|---|
| Admin | `admin@datahive.local` | `AdminPass123!` |
| Researcher | `researcher@datahive.local` | `ResearcherPass123!` |

The demo accounts are inserted only when the database is empty. A clearly labeled, deterministic synthetic churn dataset is also created for the demo researcher on first initialization, so the training flow can be shown immediately. These known credentials are for local review only: do not expose them on a public deployment, and replace or remove them before deployment. The launcher downloads tools under `.tools/`; the file database is written under `data/`, and uploaded CSVs are written under `uploads/`. All three locations are ignored by Git.

## Demo walkthrough

1. Open the public **Home** page, then sign in as Researcher. Go to **Datasets** and inspect **Synthetic churn baseline** and its profile.
2. Open **Data Model Lab**, preview the normalized rows, choose `churned` as the target and numeric input columns, then select logistic regression or decision tree. Choose the local CPU, or the local OpenCL GPU when the server detects one.
3. Open the completed run to review held-out metrics, confusion-matrix details, the test-case explorer, parameter count, throughput, and saved logs. Compare completed runs from **Experiments**.
4. Review the project team in **Collaboration**. Ask the site assistant how to upload data or test a model; use **Help desk** and **Contact** to find support or send feedback and improvement ideas.
5. Sign in as Admin to manage accounts and resources, review projects, inspect hardware status, filter usage reports, and export matching training runs from **AI operations**.

## Configuration

By default, the application uses a local H2 file database. Optional environment variables:

- `DATAHIVE_JDBC_URL`
- `DATAHIVE_DB_USER`
- `DATAHIVE_DB_PASSWORD`
- `DATAHIVE_DATA_DIR`
- `DATAHIVE_UPLOAD_DIR`
- `DATAHIVE_DEMO_MODE` (`true` by default; set to `false` to skip seeded demo accounts and data)
- `DATAHIVE_ADMIN_INVITE_CODE` (optional; required for public self-registration of Admin accounts)
- `DATAHIVE_GOOGLE_CLIENT_ID` (optional; enables Google Identity Services on sign-in and sign-up)

`DATAHIVE_JDBC_URL` may point to a supported H2 JDBC URL. By default, DataHive stores its H2 database and uploads under the current user's `.datahive` directory, independent of Tomcat's working directory. Set `DATAHIVE_DATA_DIR` or `DATAHIVE_UPLOAD_DIR` to choose other writable folders. Use the local demo accounts only for a local review; the demo setup is not production account provisioning.

Public account creation is available at `/register`. New Researcher accounts receive a personal research workspace automatically. Admin self-registration is denied unless `DATAHIVE_ADMIN_INVITE_CODE` is set to a private invite value. Google sign-in is optional: create a Google OAuth client of type **Web application**, add the app's origin (for local Tomcat, `http://localhost:8080`) as an authorized JavaScript origin, set `DATAHIVE_GOOGLE_CLIENT_ID` in the Tomcat environment, then restart Tomcat. Google ID tokens are verified on the server against Google's published signing keys, audience, issuer, expiry, verified-email claim, and a per-session nonce. No Google client secret is needed for this GIS credential flow. Existing accounts are matched by verified email; the Google role selector never changes an existing account's role.

### Configure Admin self-registration on Windows

Admin registration is intentionally protected by an invite code. Choose a private value and save it in your Windows user environment from PowerShell:

```powershell
setx DATAHIVE_ADMIN_INVITE_CODE "replace-with-your-private-code"
```

Replace the example value with your own code. Close and reopen the terminal, then restart Tomcat (or run `manage-datahive.bat start`) so the server receives the new setting. Select **Admin** on `/register` and enter the same code. Share it only with people who should be allowed to create administrator accounts. The invite code is not included in this README; never commit it to the repository. Researcher registration does not require an invite code.

Do not commit real credentials or uploaded datasets. For public deployment, use HTTPS, set secure session-cookie options, and configure production credentials outside the repository.

## Deploy to Render

The repository includes a Dockerfile for a Render **Web Service**. In Render, choose **New > Web Service**, connect the GitHub repository, select **Docker** as the runtime, and deploy from the repository root. Render builds the WAR and starts Tomcat on the port supplied by Render. The Docker image sets `DATAHIVE_DEMO_MODE=false`, so it does not create the public demo Admin account with its documented password.

In the service's **Environment** settings, add `DATAHIVE_ADMIN_INVITE_CODE` with a long, private value. After the first deploy, open your service's `/register` page and create your Admin account using that invite code. You may also add `DATAHIVE_GOOGLE_CLIENT_ID`; if you enable Google sign-in, add your Render service origin (for example, `https://your-service.onrender.com`) to the OAuth client's authorized JavaScript origins.

The default Render filesystem is ephemeral. For a short demo, the H2 database and uploads will work but can be lost when the service restarts or redeploys. To keep them, attach a **paid persistent disk** at `/var/data` and set `DATAHIVE_DATA_DIR=/var/data/db` and `DATAHIVE_UPLOAD_DIR=/var/data/uploads` in the service environment. Free Render web services cannot attach persistent disks and may spin down when idle. See [Render Docker deployment](https://render.com/docs/docker), [persistent disks](https://render.com/docs/disks), and [free service limitations](https://render.com/docs/free).

## Project layout

```text
src/main/java/org/datahive/     Java models, JDBC DAOs, services, filters, and servlets
src/main/resources/db/          Relational schema and indexes
src/main/webapp/WEB-INF/views/  JSP pages and shared sidebar
src/main/webapp/assets/         Responsive CSS and browser interactions
data/                           Local H2 files (ignored by Git)
uploads/                        Server-named normalized training tables (ignored by Git)
```

## Local model training

The built-in supervised classification workflow accepts CSV, TSV, JSON, JSON Lines, XLS, and XLSX tables up to 10 MiB, 50 columns, and 50,000 data rows. Excel uploads use the first worksheet; JSON must contain row objects, and delimited files need a header row. DataHive detects each format, normalizes it to a server-side CSV, infers column types, and profiles missing and distinct values. The Data Model Lab lets researchers inspect the saved schema and first 12 normalized rows, then select a label, numeric features, model, and local compute before launching a real run. A dataset-aware advisor flags unsupported class counts, missing labels, small datasets, and possible ID fields. Categorical feature encoding is not yet supported.

Logistic regression supports two classes, standardizes features, imputes missing values from the training split, and offers 60, 120, or 180 epochs and learning-rate settings. The CART decision tree supports two or more classes, uses Gini impurity, imputes missing feature values from the training split, and caps depth at six. Both models use a deterministic, stratified 80/20 split and report held-out accuracy, precision, recall, F1, and confusion-matrix details. Experiments save their model choice, configuration, status, timestamped logs, and metrics. The local worker runs at most two jobs at once and queues up to twelve more. Admin reports filter recorded compute time and uploaded bytes by a chosen date range.

The local option trains on the web server's CPU. A **Local GPU (OpenCL)** option is enabled when the same server running Tomcat detects an available OpenCL GPU; it runs binary logistic regression on that device. Install a current NVIDIA, AMD, or other compatible GPU driver that provides an OpenCL runtime. If no GPU is detected, DataHive disables the local GPU option and keeps CPU training available. Local GPU training currently supports logistic regression only; the decision tree remains CPU-only. Small tabular runs may not be faster on GPU because kernel setup and data transfer have overhead.

DataHive does not execute arbitrary user notebooks or save deployable model artifacts yet. It provides a supervised-classification research workflow for small tabular datasets. Training is performed locally by the DataHive server, using CPU or a detected OpenCL GPU for binary logistic regression.

## Submission

The project presentation is kept as a local deliverable and is excluded from this repository. The team roles are described on the public [Team Contributions page](/datahive/contributions). The GitHub repository contains the project source and setup instructions; upload the local PDF separately when a presentation file is required.
