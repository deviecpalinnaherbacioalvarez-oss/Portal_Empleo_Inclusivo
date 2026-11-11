package com.incluyelab.servlet;

import com.incluyelab.dao.PerfilPostulanteDAO;
import com.incluyelab.dao.PostulacionDAO;
import com.incluyelab.dao.RecursosHumanosDAO;
import com.incluyelab.model.Usuario;
import java.io.*;
import java.nio.file.*;
import java.sql.SQLException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;

/** Controlador que entrega el CV (PDF) de un postulante a quien tiene permiso. Los datos salen de los DAO. */
@WebServlet("/cv")
public class CvServlet extends HttpServlet {
    private final PostulacionDAO postulaciones = new PostulacionDAO();
    private final PerfilPostulanteDAO perfiles = new PerfilPostulanteDAO();
    private final RecursosHumanosDAO recursosHumanos = new RecursosHumanosDAO();

    protected void doGet(HttpServletRequest req,HttpServletResponse res)throws IOException{
        Usuario actor=(Usuario)req.getSession().getAttribute("usuario");int postulante=0,postulacion=0;
        try{if(req.getParameter("postulacion")!=null)postulacion=Integer.parseInt(req.getParameter("postulacion"));else postulante=Integer.parseInt(req.getParameter("usuario"));}catch(Exception ex){res.sendError(404);return;}
        if(actor==null||(!"POSTULANTE".equals(actor.getRol())&&!"EMPRESA".equals(actor.getRol())&&!"RECURSOS_HUMANOS".equals(actor.getRol()))){res.sendError(403);return;}
        try{
            if("RECURSOS_HUMANOS".equals(actor.getRol())){
                if(!recursosHumanos.puedeConsultarExpediente(actor.getIdUsuario(),postulacion)){res.sendError(403,"Debes registrar una evaluación antes de consultar el expediente privado.");return;}
                postulante=postulaciones.idPostulanteDe(postulacion);
                if(postulante==0){res.sendError(404);return;}
            }
            if("POSTULANTE".equals(actor.getRol())&&actor.getIdUsuario()!=postulante){res.sendError(403);return;}
            if("EMPRESA".equals(actor.getRol())&&!postulaciones.empresaTienePostulante(actor.getIdUsuario(),postulante)){res.sendError(403);return;}
            String[] cv=perfiles.archivoCv(postulante);
            String archivo=cv==null?null:cv[0],nombre=cv==null?null:cv[1];
            if(archivo==null||archivo.isEmpty()){res.sendError(404,"El postulante no ha adjuntado un CV.");return;}
            if(archivo.startsWith("demo:")){
                String recurso=archivo.substring("demo:".length());
                if(!recurso.matches("cv-[a-z0-9-]+\\.pdf")){res.sendError(404);return;}
                try(InputStream in=getServletContext().getResourceAsStream("/WEB-INF/demo/"+recurso)){
                    if(in==null){res.sendError(404);return;}
                    res.setContentType("application/pdf");
                    res.setHeader("X-Content-Type-Options","nosniff");
                    res.setHeader("Cache-Control","private, no-store");
                    res.setHeader("Content-Disposition","inline; filename*=UTF-8''"+java.net.URLEncoder.encode(nombre,"UTF-8").replace("+","%20"));
                    byte[] buffer=new byte[8192];int read;while((read=in.read(buffer))!=-1)res.getOutputStream().write(buffer,0,read);
                }
                return;
            }
            Path dir=Paths.get(System.getProperty("user.home"),"IncluyeLab","cv"),file=dir.resolve(archivo).normalize();if(!file.startsWith(dir)||!Files.exists(file)){res.sendError(404);return;}
            res.setContentType("application/pdf");res.setHeader("Content-Disposition","inline; filename*=UTF-8''"+java.net.URLEncoder.encode(nombre,"UTF-8").replace("+","%20"));res.setContentLengthLong(Files.size(file));Files.copy(file,res.getOutputStream());
        }catch(SQLException ex){log("No se pudo abrir el CV",ex);res.sendError(503);}
    }
}
