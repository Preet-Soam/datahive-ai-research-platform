<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="en">
<head>
    <meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><meta name="theme-color" content="#f7f8f4">
    <meta name="description" content="DataHive brings research projects, datasets, experiments, and collaboration into one clear workspace.">
    <title>DataHive | Research, connected</title>
    <link rel="preconnect" href="https://fonts.googleapis.com"><link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
    <link href="https://fonts.googleapis.com/css2?family=DM+Sans:wght@400;500;600;700&family=Manrope:wght@400;500;600;700;800&display=swap" rel="stylesheet">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/css/redesign.css?v=20261127-chat-refine2">
</head>
<body class="public-site">
<%@ include file="fragments/public-header.jspf" %>
<main>
    <section class="public-hero">
        <div class="public-hero-copy"><span class="public-kicker"><i></i> AI RESEARCH WORKSPACE</span><h1>Good research deserves <em>a clear home.</em></h1><p class="public-hero-lede">Organize projects, understand your data, run experiments, and keep your team in sync - all in one focused workspace.</p><div class="public-hero-actions"><a class="public-button" href="${pageContext.request.contextPath}${signedIn ? '/app' : '/register'}">Explore the workspace <span aria-hidden="true"></span></a><a class="public-text-link" href="${pageContext.request.contextPath}/home#workflow">See how it works <span aria-hidden="true"></span></a></div><div class="public-hero-note"><span class="public-note-check" aria-hidden="true">OK</span><span>Organized projects. Traceable runs. Shared context.</span></div></div>
        <div class="public-hero-art" aria-label="Illustration of a research project, dataset, and experiment connected in a workspace">
            <div class="public-art-orbit public-art-orbit-one"></div><div class="public-art-orbit public-art-orbit-two"></div>
            <article class="public-art-board"><div class="public-art-board-head"><span class="public-art-dot"></span><span>RESEARCH WORKSPACE</span><span class="public-art-menu">...</span></div><div class="public-art-project"><div class="public-art-project-icon">P</div><div><strong>Customer churn study</strong><small>Project workspace | 3 collaborators</small></div><span class="public-art-status">ACTIVE</span></div><div class="public-art-flow"><div class="public-art-node"><span class="public-art-node-icon node-data">CSV</span><div><small>DATASET</small><strong>churn_sample.csv</strong></div><span class="public-art-node-check">OK</span></div><span class="public-art-connector" aria-hidden="true"></span><div class="public-art-node"><span class="public-art-node-icon node-model"> </span><div><small>EXPERIMENT</small><strong>Baseline classifier</strong></div><span class="public-art-node-check">OK</span></div><span class="public-art-connector" aria-hidden="true"></span><div class="public-art-result"><span class="public-result-glyph"></span><div><small>RESULT</small><strong>Evaluation ready</strong></div><span class="public-result-arrow">></span></div></div><div class="public-art-board-foot"><span><i></i> Research flow connected</span><span>Open project <b></b></span></div></article>
            <div class="public-art-float public-art-float-top"><span class="public-float-icon">DATA</span><span><small>DATA PROFILE</small><strong>Understand your inputs</strong></span></div>
            <div class="public-art-float public-art-float-bottom"><span class="public-avatar-stack"><i>R</i><i>M</i><i>+</i></span><span><strong>Work together</strong><small>Project-level access</small></span></div>
        </div>
    </section>
    <section class="public-proof-strip" aria-label="DataHive capabilities"><span>One connected research workflow</span><i></i><span>Structured team access</span><i></i><span>Clear experiment history</span><i></i><span>Practical help when you need it</span></section>

    <section class="public-section public-platform" id="platform"><div class="public-section-heading"><span class="public-kicker">THE PLATFORM</span><h2>Everything around the experiment, in one place.</h2><p>Keep the groundwork and the findings connected so your team can focus on the research itself.</p></div>
        <div class="public-feature-grid">
            <article class="public-feature-card feature-olive"><span class="public-feature-icon">01</span><span class="public-feature-swatch"></span><h3>Projects with context</h3><p>Give every study a clear purpose, an owner, and a shared space for the people doing the work.</p><a href="${pageContext.request.contextPath}/register">Set up a workspace <b></b></a></article>
            <article class="public-feature-card feature-mint"><span class="public-feature-icon">02</span><span class="public-feature-swatch"></span><h3>Data you can inspect</h3><p>Upload CSV, TSV, JSON, JSON Lines, or Excel files. DataHive detects the format and profiles columns before training.</p><a href="${pageContext.request.contextPath}/help#datasets">Learn about datasets <b></b></a></article>
            <article class="public-feature-card feature-blue"><span class="public-feature-icon">03</span><span class="public-feature-swatch"></span><h3>Train and compare AI models</h3><p>Train local logistic regression and decision tree classifiers, review held-out metrics, and compare reproducible runs.</p><a href="${pageContext.request.contextPath}/help#experiments">Explore experiment help <b></b></a></article>
            <article class="public-feature-card feature-amber"><span class="public-feature-icon">04</span><span class="public-feature-swatch"></span><h3>Collaboration with boundaries</h3><p>Keep project membership visible and control who can see research records in each workspace.</p><a href="${pageContext.request.contextPath}/help#collaboration">Understand access <b></b></a></article>
        </div>
    </section>

    <section class="public-workflow" id="workflow"><div class="public-workflow-intro"><span class="public-kicker">A SIMPLE FLOW</span><h2>From question to result, without losing the thread.</h2><p>DataHive keeps the pieces of a research workflow close together - from the initial project brief to the results you share with your team.</p><a class="public-text-link" href="${pageContext.request.contextPath}/help">Visit the help desk <span></span></a></div><ol class="public-steps"><li><span>01</span><div><h3>Frame the question</h3><p>Create a project and give the work a clear name and purpose.</p></div><i>></i></li><li><span>02</span><div><h3>Bring in the data</h3><p>Upload a CSV, inspect its profile, and connect it to the right project.</p></div><i>></i></li><li><span>03</span><div><h3>Run and review</h3><p>Configure an experiment and follow its progress and evaluation.</p></div><i>></i></li><li><span>04</span><div><h3>Share with your team</h3><p>Keep collaborators and research records together in one workspace.</p></div><i>OK</i></li></ol></section>

    <section class="public-cta"><div><span class="public-kicker">READY WHEN YOU ARE</span><h2>Make room for better research.</h2><p>Set up your workspace and bring your next project into focus.</p></div><div class="public-cta-actions"><a class="public-button public-button-light" href="${pageContext.request.contextPath}${signedIn ? '/app' : '/register'}">Get started <span></span></a><a href="${pageContext.request.contextPath}/contact">Talk to the DataHive team</a></div><div class="public-cta-mark" aria-hidden="true">D</div></section>
</main>
<%@ include file="fragments/public-footer.jspf" %>
</body>
</html>
