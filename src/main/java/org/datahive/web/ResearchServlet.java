package org.datahive.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.datahive.dao.DatasetDao;
import org.datahive.dao.ExperimentDao;
import org.datahive.dao.ProjectDao;
import org.datahive.model.Dataset;
import org.datahive.model.Project;
import org.datahive.model.Role;
import org.datahive.model.TrainingExperiment;
import org.datahive.model.User;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;

/** Shows each researcher's current work and the next useful step in their workflow. */
@WebServlet(name = "ResearchServlet", urlPatterns = "/research")
public final class ResearchServlet extends HttpServlet {
    private final ProjectDao projectDao = new ProjectDao();
    private final DatasetDao datasetDao = new DatasetDao();
    private final ExperimentDao experimentDao = new ExperimentDao();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        User user = (User) request.getAttribute("currentUser");
        if (user.getRole() != Role.RESEARCHER) {
            response.sendRedirect(request.getContextPath() + "/admin?tab=overview");
            return;
        }
        try {
            List<Project> projects = projectDao.findVisibleTo(user);
            List<Dataset> datasets = datasetDao.findVisibleTo(user);
            List<TrainingExperiment> runs = experimentDao.listVisible(user);
            request.setAttribute("researchProjects", projects);
            request.setAttribute("researchDatasets", datasets.stream().limit(4).toList());
            request.setAttribute("researchRuns", runs.stream().limit(5).toList());
            request.setAttribute("projectCount", projects.size());
            request.setAttribute("datasetCount", datasets.size());
            request.setAttribute("runCount", runs.size());
            request.setAttribute("completedCount", runs.stream().filter(run -> "COMPLETED".equals(run.getStatus())).count());
            request.setAttribute("hasProjects", !projects.isEmpty());
            request.setAttribute("hasDatasets", !datasets.isEmpty());
            request.setAttribute("hasRuns", !runs.isEmpty());
            request.setAttribute("activePage", "research");
            request.setAttribute("initials", initials(user.getFullName()));
            request.getRequestDispatcher("/WEB-INF/views/research.jsp").forward(request, response);
        } catch (SQLException exception) {
            throw new ServletException("Could not load the research overview", exception);
        }
    }

    private static String initials(String name) {
        if (name == null || name.isBlank()) return "DH";
        String[] parts = name.trim().split("\\s+");
        return (parts[0].substring(0, 1) + (parts.length > 1 ? parts[parts.length - 1].substring(0, 1) : ""))
                .toUpperCase(Locale.ROOT);
    }
}
