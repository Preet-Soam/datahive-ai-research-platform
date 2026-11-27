package org.datahive.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.datahive.model.User;

import java.io.IOException;

/** Public product landing page and welcome route. */
@WebServlet(name = "HomeServlet", urlPatterns = {"", "/home"})
public final class HomeServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        User user = session == null ? null : (User) session.getAttribute(AuthFilter.USER_SESSION_KEY);
        request.setAttribute("currentPage", "home");
        boolean activeUser = user != null && user.isActive();
        request.setAttribute("signedIn", activeUser);
        if (activeUser) {
            request.setAttribute("currentUser", user);
            request.setAttribute("isAdmin", user.getRole() == org.datahive.model.Role.ADMIN);
        }
        request.getRequestDispatcher("/WEB-INF/views/home.jsp").forward(request, response);
    }
}
