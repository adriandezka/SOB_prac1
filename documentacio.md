1. # Pràctica 1: Desenvolupament d'un Back-end RESTful per a la Gestió de Prompts i Eines d'IA

   **Assignatura:** Sistemes Oberts  
   **Curs:** 2026-2027  
   **Grup de pràctiques:** Grup 06 (`sob_grup_06`)  
   **Autors:** Lucas Sierra i Adrian Stefan Rusu Rusu  

   ---

   ## 1. Introducció

   Aquest treball es basa en crear una aplicació que gestiona **plantilles reutilitzables (prompts)** i **eines d'execució de codi (tools)**.

   L'objectiu fonamental d'aquesta primera pràctica és el disseny, implementació i validació del **servidor web i model de dades RESTful** encarregat d'emmagatzemar, filtrar i administrar aquests recursos.

   El sistema desenvolupat gestiona tres recursos principals accessibles mitjançant HTTP/JSON:

   * **Usuaris (`Customer`):** Entitats que registren, administren i posseeixen prompts i eines, amb polítiques d'autenticació i privacitat.
   * **Prompts (`Prompt`):** Plantilles de text amb metadades, etiquetes de classificació, opcions de privacitat i dependències amb eines d'execució.
   * **Eines (`Tool`):** Programes i scripts funcionals amb descripció, control de versions i mecanismes de privacitat.

   ---

   ## 2. Estructura de la Pràctica

   L'aplicació s'ha desenvolupat sobre l'entorn **Apache NetBeans 18** seguint l'estàndard **Jakarta EE 9.1 (Web Profile)** i desplegada sobre el servidor d'aplicacions **Eclipse GlassFish 6.2.1** amb la base de dades relacional **Apache Derby (Java DB)**.

   ### 2.1. Organització de Paquets i Fitxers Font

   L'estructura de directoris del codi font (`src/java`) s'ha organitzat seguint una arquitectura en capes ben definida:

   ```text
   projecte/
   ├── src/
   │   ├── conf/
   │   │   ├── MANIFEST.MF
   │   │   └── persistence.xml                 # Configuració de la unitat de persistència JPA
   │   └── java/
   │       ├── authn/
   │       │   ├── RESTRequestFilter.java      # Filtre interceptor JAX-RS per a HTTP Basic Auth
   │       │   └── Secured.java                # Anotació Runtime per protegir endpoints
   │       ├── model/
   │       │   └── entities/
   │       │       ├── Customer.java           # Entitat JPA per a usuaris del sistema
   │       │       ├── Prompt.java             # Entitat JPA per a plantilles de prompts
   │       │       └── Tool.java               # Entitat JPA per a eines de programació
   │       └── service/
   │           ├── AbstractFacade.java         # Classe genèrica base amb operacions CRUD JPA
   │           ├── CustomerFacadeREST.java     # Controlador REST i HATEOAS per a Customer
   │           ├── JsonbContextResolver.java   # Configuració de JSON-B amb Pretty-Printing
   │           ├── PromptFacadeREST.java       # Controlador REST amb filtres BD per a Prompt
   │           ├── RESTapp.java                # Classe Application que defineix la ruta /rest/api/v1
   │           └── ToolFacadeREST.java         # Controlador REST amb filtres BD per a Tool
   └── web/
       ├── WEB-INF/
       │   └── glassfish-resources.xml         # Definició del Connection Pool i JDBC DataSource
       ├── install.jsp                         # Script SQL d'inicialització i càrrega de dades
       └── test_db.jsp                         # Pàgina de diagnòstic de l'estat físic de la BD
   ```

   ### 2.2. Model de Dades i Entitats JPA

   El model relacional s'ha construït mitjançant **Jakarta Persistence (JPA / EclipseLink)**:

   1. **`Customer` (Taula `CUSTOMER`):**
      * `id` (`Long`, Clau Primària, `@Id`, `@GeneratedValue(strategy = GenerationType.IDENTITY)`).
      * `nom` (`String`, `@Column(name = "nombre", nullable = false)`): Nom complet.
      * `user` (`String`, `@Column(name = "username", nullable = false, unique = true)`): Nom d'usuari únic per a login.
      * `pass` (`String`, `@Column(name = "password", nullable = false)`, `@JsonbTransient`): Contrasenya de l'usuari, estrictament protegida de la serialització JSON.

   2. **`Tool` (Taula `TOOL`):**
      * `id` (`Long`, Clau Primària).
      * `nom` (`String`, no nul): Nom de l'eina.
      * `descripcio` (`String`): Descripció funcional.
      * `llenguatge` (`String`, no nul): Llenguatge de programació (`Python`).
      * `codi` (`String`, `@Lob`, no nul): Codi font de l'eina (emmagatzemat com a `CLOB` per admetre scripts llargs).
      * `versio` (`String`): Control semàntic de versions (ex. `1.0`, `2.0`).
      * `dataCreacio` (`LocalDate`, no nul): Data de registre.
      * `privat` (`boolean`, no nul): Indicador de visibilitat pública o privada.
      * `autor` (`@ManyToOne Customer`): Relació de molts a un envers l'usuari creador.

   3. **`Prompt` (Taula `PROMPT`):**
      * `id` (`Long`, Clau Primària).
      * `titol` (`String`, no nul): Títol descriptiu del prompt.
      * `descripcio` (`String`): Descripció de la tasca que executa el prompt.
      * `plantilla` (`String`, `@Lob`, no nul): Contingut del prompt per a l'LLM (`CLOB`).
      * `dataCreacio` (`LocalDate`, no nul): Data de registre.
      * `privat` (`boolean`, no nul): Indicador de visibilitat pública o privada.
      * `autor` (`@ManyToOne Customer`): Usuari creador.
      * `etiquetes` (`Set<String>`, `@ElementCollection(fetch = FetchType.EAGER)`): Conjunt d'etiquetes  emmagatzemades per categories a la taula auxiliar `PROMPT_ETIQUETES(PROMPT_ID, ETIQUETA)`.
      * `tools` (`Set<Tool>`, `@ManyToMany(fetch = FetchType.EAGER)`): Relació molts a molts gestionada mitjançant la taula d'unió `PROMPT_TOOL(PROMPT_ID, TOOLS_ID)`.

   ---

   ## 3. Decisions de Disseny

   Durant la fase de planificació i implementació s'han pres diverses decisions de disseny  per garantir el funcionament i compliment de l'enunciat:

   ### 3.1. Unificació de la Seguretat en l'Entitat `Customer`

   A la plantilla original hi havia una entitat aïllada anomenada `Credentials`. Mantenir dues taules d'usuaris independents (`Credentials` i `Customer`) portava redundància de dades, riscos de desincronització en modificacions i complexitat innecessària.  
   **Decisió adoptada:** S'ha unificat tota la informació a `Customer`, afegint la consulta `@NamedQuery(name = "Customer.findByUser", query = "SELECT c FROM Customer c WHERE LOWER(c.user) = LOWER(:user)")`. El filtre interceptor `RESTRequestFilter` consulta directament aquesta entitat, garantint un model net i coherent.

   ### 3.2. Filtratge 100% en Base de Dades (JPQL)

   Tots els mètodes de consulta amb filtres (`author`, `language`, `tag`) construeixen sentències JPQL dinàmiques mitjançant paràmetres parametritzats:

   * Per als filtres de text: `LOWER(t.autor.user) = LOWER(:author)` o `LOWER(t.llenguatge) = LOWER(:language)`.
   * Per al filtratge d'etiquetes a la col·lecció de prompts: s'ha emprat l'operador natiu `:tag MEMBER OF p.etiquetes`. Això delega l'operació `JOIN` directament al motor SQL de Derby, optimitzant el rendiment.

   ### 3.3. Implementació del Principi HATEOAS a `Customer`

   Per complir el requisit de l'enunciat d'indicar l'enllaç a l'últim prompt i a l'última eina afegits per l'usuari, l'endpoint `GET /rest/api/v1/customer/{id}` no es limita a retornar dades estàtiques:

   * S'executen dues consultes JPQL optimitzades (`setMaxResults(1)`) que recuperen l'identificador de l'últim prompt i de l'última eina creats pel client (`ORDER BY p.id DESC`).
   * Es construeix dinàmicament l'objecte JSON `_links` amb les URIs relatives (`/prompt/{id}` i `/tool/{id}`), que permeten la navegació autònoma de clients REST.

   ### 3.4. Gestió de Visibilitat (Públic vs. Privat)

   S'ha dissenyat una política de seguretat en dos nivells:

   1. **En llistats col·lectius (`GET /tool`, `GET /prompt`):** Si la petició és anònima i un recurs té marcat `privat = true`, el controlador aplica una projecció que omet el codi font o la plantilla, retornant únicament les dades públiques permeses. 
   2. **En consulta unitària (`GET /tool/{id}`, `GET /prompt/{id}`):** Si el recurs és privat, el mètode verifica les credencials del client mitjançant la capçalera `Authorization`. Si no és un usuari registrat, avorta la petició retornant un codi `401 Unauthorized`.

   ### 3.5. Formateig de Respostes JSON (*Pretty-Printing*)

   Per defecte, els motors JAX-RS retornen cadenes JSON comprimides en una única línia. Per millorar la inspecció durant el desenvolupament i la claredat en navegadors, hem implementat el proveïdor `@Provider JsonbContextResolver` amb `withFormatting(true)`, per generar respostes amb sagnat i salts de línia estàndard.

   ### 3.6. Ampliacions Opcionals Implementades 

   Per tal de complir amb els requeriments opcionals, s'han desenvolupat les següents millores:

   1. **Implementació de mètodes opcionals:**
      * `PUT /rest/api/v1/prompt/{id}` (modificació de prompts).
      * `PUT /rest/api/v1/prompt/{id}/tools` (actualització de la llista d'eines associades).
      * `PUT /rest/api/v1/tool/{id}` (modificació d'eines).
      * `DELETE /rest/api/v1/tool/{id}` (esborrat d'eines).
      * `PUT /rest/api/v1/customer/{id}` (actualització de perfils d'usuari).
   2. **Gestió semàntica de codis d'estat i missatges d'error:** Ús de `201 Created` amb la capçalera `Location`, `400 Bad Request` amb missatge JSON descriptiu de validació, `401 Unauthorized` per a la falta de credencials, `403 Forbidden` per a credencials incorrectes, i `404 Not Found`.
   3. **Comprovació completa de proves automatitzades a Postman:** Conjunt de tests mitjançant scripts de JavaScript (`pm.test`).

   ---

   ## 4. Jocs de Proves Realitzats

   S'ha dissenyat una col·lecció completa a **Postman** (`SOB_Prac1_Postman_Collection.json`) amb proves d'integració automatitzades que cobreixen tots els fluxos positius, negatius i d'excepcions.

   ### 4.1. Resum de Casos de Prova Executats

   | Mètode | Endpoint                | Objectiu del Test              |    Codi Esperat    | Aserció Automatitzada                                        |
   | :----- | :---------------------- | :----------------------------- | :----------------: | :----------------------------------------------------------- |
   | `GET`  | `/customer`             | Llistar tots els usuaris       |      `200 OK`      | Comprova que és un array i que cap objecte conté el camp `pass` o `password`. |
   | `GET`  | `/customer/1`           | Detall d'usuari existent       |      `200 OK`      | Comprova l'estructura HATEOAS (`_links.last-prompt-added` i `last-tool-added`). |
   | `GET`  | `/customer/9999`        | Usuari inexistent              |  `404 Not Found`   | Comprova el codi 404 i el missatge d'error JSON.             |
   | `GET`  | `/tool`                 | Llistar eines (anònim)         |      `200 OK`      | Verifica que les eines privades no inclouen `codi` ni `descripcio`. |
   | `GET`  | `/tool?language=Python` | Filtre per llenguatge a la BD  |      `200 OK`      | Valida que totes les eines retornades pertanyen al llenguatge Python. |
   | `GET`  | `/tool/1`               | Consulta d'eina pública        |      `200 OK`      | Verifica que es retorna la informació completa incloent el camp `codi`. |
   | `GET`  | `/tool/2`               | Eina privada sense credencials | `401 Unauthorized` | Comprova que es rebutja l'accés sense autenticació.          |
   | `GET`  | `/tool/2` (Auth)        | Eina privada amb `sob:sob`     |      `200 OK`      | Verifica que l'usuari registrat té accés al codi privat.     |
   | `POST` | `/tool` (Sense Auth)    | Creació d'eina sense login     | `401 Unauthorized` | Comprova la protecció de l'anotació `@Secured`.              |
   | `POST` | `/tool` (Auth)          | Creació d'eina vàlida          |   `201 Created`    | Valida que es retorna el nou ID i la capçalera HTTP `Location`. |
   | `POST` | `/tool` (Nom buit)      | Validació de dades d'entrada   | `400 Bad Request`  | Comprova que es rebutgen eines sense nom.                    |
   | `GET`  | `/prompt`               | Llistar prompts ordenats       |      `200 OK`      | Verifica l'ordenació alfabètica per títol.                   |
   | `GET`  | `/prompt?tag=ia`        | Filtre per etiqueta a la BD    |      `200 OK`      | Comprova que els prompts retornats contenen l'etiqueta `'ia'` a la BD. |
   | `GET`  | `/prompt/1`             | Consulta de prompt públic      |      `200 OK`      | Verifica el retorn de la plantilla completa.                 |
   | `GET`  | `/prompt/2`             | Prompt privat sense auth       | `401 Unauthorized` | Comprova que es bloqueja la visualització de plantilles privades. |
   | `GET`  | `/prompt/2` (Auth)      | Prompt privat amb `sob:sob`    |      `200 OK`      | Valida l'accés complet per a usuaris autenticats.            |
   | `GET`  | `/prompt/1/tools`       | Eines associades al Prompt 1   |      `200 OK`      | Verifica la recuperació de la relació Many-to-Many.          |
   | `POST` | `/prompt` (Auth)        | Creació de prompt vàlid        |   `201 Created`    | Comprova la persistència del prompt i l'associació d'eines.  |
   | `PUT`  | `/prompt/1/tools`       | Actualitzar eines associades   |      `200 OK`      | Verifica que s'actualitza l'associació a partir d'un array d'IDs `[1, 3]`. |

   ---

   ## 5. Conclusions

   El desenvolupament d'aquesta primera pràctica ha permès assolir amb èxit tots els objectius següents:

   1. S'ha construït una **API REST**, fent us de Jakarta EE 9 i GlassFish 6.
   2. S'ha comprovat la importància de delegar les consultes de cerca i filtratge al motor relacional de la base de dades mitjançant **JPQL**, evitant la càrrega ineficient de dades en memòria.
   3. S'ha aplicat el principi de **HATEOAS**, millorant la navegabilitat.
   4. L'adopció d'un conjunt de **proves automatitzades a Postman** que garanteix una verificació dels requeriments de seguretat, codis HTTP i casos prova.

   ---

   ## 6. Manual d'Instal·lació i Posada en Funcionament

   El procediment de desplegament ha de ser a NetBeans:

   ### Pas 1: Obrir el Projecte a NetBeans

   1. Obriu Apache NetBeans.
   2. Aneu a `File` $\rightarrow$ `Open Project...` i seleccioneu la carpeta del projecte (`projecte`).

   ### Pas 2: Iniciar els Serveis (Derby i GlassFish)

   1. A la pestanya **Services** (lateral esquerra):
      * Desplegueu **Databases** $\rightarrow$ clic dret a **Java DB** $\rightarrow$ **Start Server** (escolta al port `1527`).
      * Desplegueu **Servers** $\rightarrow$ clic dret a **GlassFish Server** $\rightarrow$ **Start** (escolta al port `8080`).

   ### Pas 3: Desplegar la Pràctica (Deploy)

   1. A la pestanya **Projects**, feu clic dret sobre el projecte **projecte** $\rightarrow$ **Deploy** (o premeu **F6** / *Run*).
   2. El servidor compilarà el codi, establirà el *Connection Pool* amb la base de dades `sob_grup_06` (amb creació automàtica) i desplegarà el paquet WAR.

   ### Pas 4: Carregar les Dades Inicials de Prova (`install.jsp`)

   1. Obriu el navegador web i accediu a la següent adreça:

      ```text
      http://localhost:8080/projecte/install.jsp
      ```

   2. Aquest script carregarà automàticament les taules i els registres de prova, incloent l'usuari obligatori:

      * **Usuari de prova:** `sob`
      * **Contrasenya:** `sob`
      * *(També es creen els usuaris `lucas` / `lucas123` i `adrian` / `adrian123`, juntament amb eines i prompts públics i privats).*

   ### Pas 5: Execució de les Proves (Client Postman)

   1. Obriu **Postman**.
   2. Premeu el botó **Import** i seleccioneu el fitxer `SOB_Prac1_Postman_Collection.json`.
   3. Feu clic als tres punts de la col·lecció importada $\rightarrow$ **Run collection** $\rightarrow$ **Run SOB - Pràctica 1**.
   4. Totes les proves s'executaran de manera seqüencial verificant la totalitat de la funcionalitat del servidor.
