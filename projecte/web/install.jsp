<%@ page contentType="text/html" pageEncoding="UTF-8" %>
<%@ page import = "java.sql.*" %>

<!DOCTYPE html>
<html>
    <head>
        <meta http-equiv="Content-Type" content="text/html; charset=UTF-8">
        <title>Database SQL Load</title>
    </head>
    <style>
        .error {
            color: red;
        }
        pre {
            color: green;
        }
    </style>
    <body>
        <h2>Database SQL Load</h2>
        <%
            /* How to customize:
             * 1. Update the database name on dbname.
             * 2. Create the list of tables, under tablenames[].
             * 3. Create the list of table definition, under tables[].
             * 4. Create the data into the above table, under data[]. 
             * 
             * If there is any problem, it will exit at the very first error.
             */
            String dbname = "sob_grup_06";
            String schema = "ROOT";
            Class.forName("org.apache.derby.jdbc.ClientDriver");
            /* this will generate database if not exist */
            Connection con = DriverManager.getConnection("jdbc:derby://localhost:1527/" + dbname, "root", "root");
            Statement stmt = con.createStatement();
            
            /* inserting data */
            String data[] = new String[]{
                // Usuarios iniciales (sob es obligatorio por enunciado)
                "INSERT INTO " + schema + ".CUSTOMER (NOMBRE, USERNAME, PASSWORD) VALUES ('SOB Admin', 'sob', 'sob')",
                "INSERT INTO " + schema + ".CUSTOMER (NOMBRE, USERNAME, PASSWORD) VALUES ('Lucas Sierra', 'lucas', 'lucas123')",
                "INSERT INTO " + schema + ".CUSTOMER (NOMBRE, USERNAME, PASSWORD) VALUES ('Adrian Rusu', 'adrian', 'adrian123')",

                // Herramientas iniciales (Tool)
                // Les claus externes es resolen per nom (subconsulta), no amb IDs fixos:
                // els IDENTITY no comencen sempre per 1 i els IDs fixos fallaven.
                "INSERT INTO " + schema + ".TOOL (NOM, DESCRIPCIO, LLENGUATGE, CODI, VERSIO, DATACREACIO, PRIVAT, AUTOR_ID) VALUES ('Calculadora Python', 'Realitza calculs matemátics basiques', 'Python', 'def calcular(a, b): return a + b', '1.0', DATE('2026-11-20'), 0, (SELECT ID FROM " + schema + ".CUSTOMER WHERE USERNAME = 'sob'))",
                "INSERT INTO " + schema + ".TOOL (NOM, DESCRIPCIO, LLENGUATGE, CODI, VERSIO, DATACREACIO, PRIVAT, AUTOR_ID) VALUES ('Web Scraper', 'Eina per extreure dades web', 'Python', 'import urllib.request\ndef scrape(url): return urllib.request.urlopen(url).read()', '1.2', DATE('2026-11-21'), 1, (SELECT ID FROM " + schema + ".CUSTOMER WHERE USERNAME = 'lucas'))",
                "INSERT INTO " + schema + ".TOOL (NOM, DESCRIPCIO, LLENGUATGE, CODI, VERSIO, DATACREACIO, PRIVAT, AUTOR_ID) VALUES ('Formatejador JSON', 'Formateja cadenes JSON', 'Python', 'import json\ndef format_json(d): return json.dumps(d, indent=2)', '2.0', DATE('2026-11-22'), 0, (SELECT ID FROM " + schema + ".CUSTOMER WHERE USERNAME = 'sob'))",

                // Prompts iniciales
                "INSERT INTO " + schema + ".PROMPT (TITOL, DESCRIPCIO, PLANTILLA, DATACREACIO, PRIVAT, AUTOR_ID) VALUES ('Generador de Resums', 'Genera resums clars d un text donat', 'Resumeix el seguent text en 3 punts clau:\n{text}', DATE('2026-11-21'), 0, (SELECT ID FROM " + schema + ".CUSTOMER WHERE USERNAME = 'sob'))",
                "INSERT INTO " + schema + ".PROMPT (TITOL, DESCRIPCIO, PLANTILLA, DATACREACIO, PRIVAT, AUTOR_ID) VALUES ('Analitzador de Codi Segur', 'Prompt privat per analitzar vulnerabilitats de seguretat', 'Analitza el seguent codi cercant forats de seguretat:\n{codi}', DATE('2026-11-22'), 1, (SELECT ID FROM " + schema + ".CUSTOMER WHERE USERNAME = 'lucas'))",

                // Etiquetes dels prompts
                "INSERT INTO " + schema + ".PROMPT_ETIQUETES (PROMPT_ID, ETIQUETA) VALUES ((SELECT ID FROM " + schema + ".PROMPT WHERE TITOL = 'Generador de Resums'), 'ia')",
                "INSERT INTO " + schema + ".PROMPT_ETIQUETES (PROMPT_ID, ETIQUETA) VALUES ((SELECT ID FROM " + schema + ".PROMPT WHERE TITOL = 'Generador de Resums'), 'resum')",
                "INSERT INTO " + schema + ".PROMPT_ETIQUETES (PROMPT_ID, ETIQUETA) VALUES ((SELECT ID FROM " + schema + ".PROMPT WHERE TITOL = 'Generador de Resums'), 'text')",
                "INSERT INTO " + schema + ".PROMPT_ETIQUETES (PROMPT_ID, ETIQUETA) VALUES ((SELECT ID FROM " + schema + ".PROMPT WHERE TITOL = 'Analitzador de Codi Segur'), 'seguretat')",
                "INSERT INTO " + schema + ".PROMPT_ETIQUETES (PROMPT_ID, ETIQUETA) VALUES ((SELECT ID FROM " + schema + ".PROMPT WHERE TITOL = 'Analitzador de Codi Segur'), 'python')",

                // Relació ManyToMany: Prompt <-> Tool
                "INSERT INTO " + schema + ".PROMPT_TOOL (PROMPT_ID, TOOLS_ID) VALUES ((SELECT ID FROM " + schema + ".PROMPT WHERE TITOL = 'Generador de Resums'), (SELECT ID FROM " + schema + ".TOOL WHERE NOM = 'Calculadora Python'))",
                "INSERT INTO " + schema + ".PROMPT_TOOL (PROMPT_ID, TOOLS_ID) VALUES ((SELECT ID FROM " + schema + ".PROMPT WHERE TITOL = 'Analitzador de Codi Segur'), (SELECT ID FROM " + schema + ".TOOL WHERE NOM = 'Web Scraper'))"
            };

            // Si ya hay clientes, la carga inicial ya se hizo: no insertar nada
            ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + schema + ".CUSTOMER");
            rs.next();
            int clientes = rs.getInt(1);
            if (clientes > 0) {
                out.println("<p>La base de datos ya tiene " + clientes + " clientes. No se carga nada.</p>");
            }
            for (String datum : (clientes > 0 ? new String[0] : data)) {
                try {
                    stmt.executeUpdate(datum);
                    out.println("<pre> -> " + datum + "<pre>");
                } catch (SQLException sqle) {
                    // Muestra el error real, no solo "ya existe"
                    out.println("<span style='color: red;'>[Error] " + datum + " => " + sqle.getMessage() + "</span><br/>");
                }
            }
        %>
        <button onclick="window.location='<%=request.getSession().getServletContext().getContextPath()%>'">Go home</button>
    </body>
</html>
