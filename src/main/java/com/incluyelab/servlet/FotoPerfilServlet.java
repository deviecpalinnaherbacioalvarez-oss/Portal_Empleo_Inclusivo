package com.incluyelab.servlet;

import com.incluyelab.dao.PerfilPostulanteDAO;
import com.incluyelab.dao.PostulacionDAO;
import com.incluyelab.model.Usuario;
import java.io.*;
import java.nio.file.*;
import java.sql.SQLException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;

/** Controlador que entrega la foto de perfil de un postulante a quien tiene permiso. Los datos salen de los DAO. */
@WebServlet("/foto-perfil")
public class FotoPerfilServlet extends HttpServlet {
    private final PostulacionDAO postulaciones = new PostulacionDAO();
    private final PerfilPostulanteDAO perfiles = new PerfilPostulanteDAO();

    protected void doGet(HttpServletRequest req,HttpServletResponse res)throws IOException{
        Usuario actor=(Usuario)req.getSession().getAttribute("usuario");int postulante;
        try{postulante=Integer.parseInt(req.getParameter("usuario"));}catch(Exception ex){res.sendError(404);return;}
        if(actor==null||(!"POSTULANTE".equals(actor.getRol())&&!"EMPRESA".equals(actor.getRol())&&!"RECURSOS_HUMANOS".equals(actor.getRol()))){res.sendError(403);return;}
        try{
            if("POSTULANTE".equals(actor.getRol())&&actor.getIdUsuario()!=postulante){res.sendError(403);return;}
            if("EMPRESA".equals(actor.getRol())&&!postulaciones.empresaTienePostulante(actor.getIdUsuario(),postulante)){res.sendError(403);return;}
            if("RECURSOS_HUMANOS".equals(actor.getRol())&&!postulaciones.existePostulacionDe(postulante)){res.sendError(403);return;}
            String archivo=perfiles.archivoFoto(postulante);
            if(archivo==null||archivo.isEmpty()||archivo.startsWith("asset:")){res.sendError(404);return;}
            Path dir=Paths.get(System.getProperty("user.home"),"IncluyeLab","fotos"),file=dir.resolve(archivo).normalize();if(!file.startsWith(dir)||!Files.exists(file)){res.sendError(404);return;}
            res.setContentType("image/jpeg");res.setHeader("Cache-Control","private, max-age=300");res.setContentLengthLong(Files.size(file));Files.copy(file,res.getOutputStream());
        }catch(SQLException ex){log("No se pudo abrir la foto de perfil",ex);res.sendError(503);}
    }
}
