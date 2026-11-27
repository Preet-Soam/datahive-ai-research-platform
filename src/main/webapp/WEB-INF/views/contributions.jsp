<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="en">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <meta name="theme-color" content="#f7f8f4">
    <meta name="description" content="Meet the DataHive project team and see how each member contributed to the AI research platform.">
    <title>Team Contributions | DataHive</title>
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
    <link href="https://fonts.googleapis.com/css2?family=DM+Sans:wght@400;500;600;700&family=Manrope:wght@400;500;600;700;800&display=swap" rel="stylesheet">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/css/redesign.css?v=20261127-team">
</head>
<body class="public-site">
<%@ include file="fragments/public-header.jspf" %>
<main class="public-interior contributions-page">
    <section class="public-interior-hero contributions-hero">
        <div>
            <span class="public-kicker">THE PEOPLE BEHIND DATAHIVE</span>
            <h1>Four people, one research workspace.</h1>
            <p>DataHive brings together product design, data preparation, local model training, and the support features that make a research project usable from end to end.</p>
            <div class="contact-hero-meta" aria-label="Team size and project focus">
                <span><i>04</i> Team members</span>
                <span><i>01</i> Shared platform</span>
                <span><i>AI</i> Local-first research</span>
            </div>
        </div>
        <div class="contributions-hero-art" aria-hidden="true">
            <div class="contributions-orbit contributions-orbit-one"></div>
            <div class="contributions-orbit contributions-orbit-two"></div>
            <div class="contributions-hub"><span>DH</span><strong>DataHive</strong><small>Built together</small></div>
            <span class="contributions-node contributions-node-one">UI</span>
            <span class="contributions-node contributions-node-two">DATA</span>
            <span class="contributions-node contributions-node-three">AI</span>
            <span class="contributions-node contributions-node-four">TEAM</span>
        </div>
    </section>

    <section class="contributions-intro" aria-labelledby="contributions-heading">
        <div>
            <span class="public-kicker">TEAM CONTRIBUTIONS</span>
            <h2 id="contributions-heading">Different areas of work. One connected product.</h2>
        </div>
        <p>Each member focused on a core part of the experience, with integration and review shared across the team.</p>
    </section>

    <section class="contributions-grid" aria-label="Individual team contributions">
        <article class="contributor-card contributor-card-ui">
            <div class="contributor-card-top"><span class="contributor-initials">RC</span><span class="contributor-number">01</span></div>
            <p class="contributor-focus">TEAM CAPTAIN &amp; PRODUCT EXPERIENCE</p>
            <h2>Riya Choudhary</h2>
            <p class="contributor-summary">Led the team while shaping the public experience and keeping the researcher journey easy to follow.</p>
            <ul>
                <li>Coordinated work across design, data intake, training, and integration.</li>
                <li>Designed the visual direction, page structure, and responsive layouts.</li>
                <li>Built the home, sign-in, and account creation experiences.</li>
            </ul>
        </article>

        <article class="contributor-card contributor-card-data">
            <div class="contributor-card-top"><span class="contributor-initials">SG</span><span class="contributor-number">02</span></div>
            <p class="contributor-focus">DATA PREPARATION</p>
            <h2>Samriddhi Gupta</h2>
            <p class="contributor-summary">Focused on bringing research data into the workspace and making it understandable before training.</p>
            <ul>
                <li>Implemented tabular data ingestion for CSV, TSV, JSON, JSON Lines, and Excel.</li>
                <li>Added format detection, column profiling, and dataset previews.</li>
                <li>Connected datasets to research projects and model setup.</li>
            </ul>
        </article>

        <article class="contributor-card contributor-card-model">
            <div class="contributor-card-top"><span class="contributor-initials">PS</span><span class="contributor-number">03</span></div>
            <p class="contributor-focus">LOCAL MODEL TRAINING</p>
            <h2>Preet Soam</h2>
            <p class="contributor-summary">Built the local training path and the evidence researchers need to assess a run.</p>
            <ul>
                <li>Implemented CPU model training and the OpenCL GPU logistic-regression path.</li>
                <li>Added run configuration, progress reporting, and hardware status details.</li>
                <li>Connected evaluation metrics and held-out predictions to experiment review.</li>
            </ul>
        </article>

        <article class="contributor-card contributor-card-team">
            <div class="contributor-card-top"><span class="contributor-initials">KS</span><span class="contributor-number">04</span></div>
            <p class="contributor-focus">INTEGRATION &amp; SUPPORT</p>
            <h2>Kinjal Singh</h2>
            <p class="contributor-summary">Connected the product areas and added the tools needed to run a shared workspace.</p>
            <ul>
                <li>Integrated project collaboration, account roles, and administrator tools.</li>
                <li>Built the Help desk, Contact, and in-product guidance experiences.</li>
                <li>Prepared setup instructions and reviewed the complete researcher journey.</li>
            </ul>
        </article>
    </section>

    <section class="contributions-note">
        <span class="contributions-note-mark" aria-hidden="true">DH</span>
        <div><span class="public-kicker">A SHARED RESULT</span><h2>Designed as one connected workflow.</h2><p>From the first project brief to an evaluated model run, the team worked toward a single clear path for local AI research.</p></div>
        <a class="public-button" href="${pageContext.request.contextPath}/home#workflow">Explore the workflow <span aria-hidden="true"></span></a>
    </section>
</main>
<%@ include file="fragments/public-footer.jspf" %>
</body>
</html>
