# Pràctica 1: Desenvolupament d'un Back-end RESTful per a la Gestió de Prompts i Eines d'IA

**Assignatura:** Sistemes Oberts
**Curs:** 2026-2027
**Grup de pràctiques:** Grup 06 (`sob_grup_06`)
**Autors:** Lucas Sierra i Adrian Stefan Rusu Rusu
**Data:** 19/12/2026

---

## 1. Introducció

Aquest treball consisteix a crear una aplicació que gestiona **plantilles reutilitzables (prompts)** i **eines d'execució de codi (tools)**, i que permet que els usuaris registrats els creïn i els mantinguin.

L'objectiu d'aquesta primera pràctica és el disseny, la implementació i la validació del **servidor web i del model de dades RESTful** encarregat d'emmagatzemar, filtrar i administrar aquests recursos. El client web amb Jakarta MVC serà objecte de la segona pràctica.

El sistema gestiona tres recursos principals, accessibles mitjançant HTTP i JSON:

* **Usuaris (`customer`):** registren i administren prompts i eines. S'autentiquen amb HTTP Basic.
* **Prompts (`prompt`):** plantilles de text amb títol, descripció, etiquetes, visibilitat i eines associades.
* **Eines (`tool`):** programes Python amb codi, versió i visibilitat.

---

## 2. Estructura de la Pràctica

L'aplicació s'ha desenvolupat amb **Apache NetBeans 18**, seguint **Jakarta EE 9.1 (Web Profile)**, i es desplega al servidor **Eclipse GlassFish 6.2.1** amb la base de dades **Apache Derby (Java DB)**. La versió de la JDK és la 17.

### 2.1. Organització de fitxers

```text
projecte/
├── src/
│   ├── conf/
│   │   └── persistence.xml                  # Unitat de persistència JPA (Homework1PU)
│   └── java/
│       ├── authn/
│       │   ├── AuthUtil.java                # Autenticació HTTP Basic compartida, propietat i cerca de Customer
│       │   ├── RESTRequestFilter.java       # Filtre JAX-RS que aplica @Secured (401 / 403)
│       │   └── Secured.java                 # Anotació de runtime per protegir endpoints
│       ├── model/
│       │   ├── dto/
│       │   │   ├── CustomerRef.java         # Resum d'usuari sense contrasenya
│       │   │   ├── PromptDTO.java           # Representació JSON d'un prompt (entrada i sortida)
│       │   │   ├── ToolDTO.java             # Representació JSON d'una eina (entrada i sortida)
│       │   │   └── ToolRef.java             # Referència a una eina dins d'un prompt
│       │   └── entities/
│       │       ├── Customer.java            # Entitat JPA: usuari
│       │       ├── Prompt.java              # Entitat JPA: prompt
│       │       └── Tool.java                # Entitat JPA: eina
│       └── service/
│           ├── AbstractFacade.java          # Operacions CRUD genèriques sobre JPA
│           ├── CustomerFacadeREST.java      # Recurs /customer (llistat, HATEOAS, PUT)
│           ├── PromptFacadeREST.java        # Recurs /prompt
│           ├── RESTapp.java                 # Application amb @ApplicationPath("rest/api/v1")
│           └── ToolFacadeREST.java          # Recurs /tool
└── web/
    ├── WEB-INF/
    │   └── glassfish-resources.xml          # Connection pool i DataSource JDBC
    ├── install.jsp                          # Càrrega inicial de dades (només si la base és buida)
    └── test_db.jsp                          # Diagnòstic de l'estat de la base de dades
```

La carpeta `projecte` és la mateixa a `SOB_prac1` i a `SOB_prac2`. La col·lecció de Postman es troba a l'arrel de cada carpeta (`SOB_Prac1_Postman_v2.json`).

### 2.2. Model de dades i entitats JPA

El model relacional s'ha construït amb **Jakarta Persistence (JPA, EclipseLink)**. Hi ha tres entitats:

1. **`Customer` (taula `CUSTOMER`):**
   * `id`: clau primària (`IDENTITY`).
   * `nom`: nom complet (columna `NOMBRE`, no nul).
   * `user`: nom d'usuari únic per a l'inici de sessió (columna `USERNAME`, no nul, únic).
   * `pass`: contrasenya (columna `PASSWORD`, no nul), anotada amb `@JsonbTransient`: mai no s'envia en JSON.

2. **`Tool` (taula `TOOL`):**
   * `id`, `nom` (no nul), `descripcio`, `llenguatge` (no nul), `codi` (`@Lob`, no nul), `versio`, `dataCreacio` (no nul), `privat` (no nul).
   * `autor`: `@ManyToOne Customer`.

3. **`Prompt` (taula `PROMPT`):**
   * `id`, `titol` (no nul), `descripcio`, `plantilla` (`@Lob`, no nul), `dataCreacio` (no nul), `privat` (no nul).
   * `autor`: `@ManyToOne Customer`.
   * `etiquetes`: `Set<String>` a la taula `PROMPT_ETIQUETES(PROMPT_ID, ETIQUETA)`.
   * `tools`: `Set<Tool>` a la taula d'unió `PROMPT_TOOL(PROMPT_ID, TOOLS_ID)`, amb `@ManyToMany`.

Els recursos REST no són les entitats: la capa `model/dto` fa de representació JSON, de manera que el contracte de l'API no depèn de l'estructura de la base de dades.

---

## 3. Decisions de Disseny

### 3.1. Un sol model d'usuaris: `Customer`

La plantilla original tenia una entitat `Credentials` a part de `Customer`. Dues taules d'usuaris porten redundància i risc de desincronització. **Decisió:** tota la informació d'usuari es guarda a `Customer`. El filtre `RESTRequestFilter` i `AuthUtil` consulten directament `Customer` amb la consulta `Customer.findByUser`. La classe `Credentials` s'ha eliminat.

### 3.2. Filtratge a la base de dades (JPQL)

Els filtres `author`, `language` i `tag` es resolen amb JPQL dinàmic i paràmetres vinculats, sense filtrar programàticament en Java:

* `LOWER(t.autor.user) = LOWER(:author)` i `LOWER(t.llenguatge) = LOWER(:language)`.
* `:tag MEMBER OF p.etiquetes` per filtrar per etiqueta.

### 3.3. HATEOAS a `Customer`

`GET /customer/{id}` retorna `_links` amb `last-prompt-added` i `last-tool-added`. Per calcular-los es fan dues consultes amb `ORDER BY id DESC` i `setMaxResults(1)`. Si l'usuari no té prompts o eines, l'enllaç corresponent no apareix.

### 3.4. Visibilitat pública i privada

El control de visibilitat té dos nivells:

1. **Llistats (`GET /prompt`, `GET /tool`):** un anònim rep els recursos privats amb una projecció reduïda:
   * Prompt privat: `id`, `titol`, `autor` i `dataCreacio`.
   * Eina privada: `id`, `nom`, `autor` i `llenguatge`.
2. **Detall i subrecursos (`GET /prompt/{id}`, `GET /tool/{id}`, `GET /prompt/{id}/tools`):** si el recurs és privat i la petició no porta credencials vàlides, es retorna `401 Unauthorized`. Els usuaris autenticats hi tenen accés complet.

### 3.5. Autorització per propietat

L'autenticació (qui ets) no és el mateix que l'autorització (què pots fer). Per això, a més de l'`@Secured`:

* **Crear** (`POST /prompt`, `POST /tool`): l'autor indicat ha de ser l'usuari autenticat. Si no, `403 Forbidden`.
* **Modificar i esborrar** (`PUT /prompt/{id}`, `PUT /prompt/{id}/tools`, `PUT /tool/{id}`, `DELETE /tool/{id}`): només ho pot fer l'autor del recurs. Si no, `403 Forbidden`.
* **Perfil** (`PUT /customer/{id}`): només es pot modificar el propi perfil. Si no, `403 Forbidden`.

Els codis d'autenticació són: `401 Unauthorized` si falten credencials o l'usuari no existeix, i `403 Forbidden` si la contrasenya és incorrecta.

### 3.6. Mètodes `PUT` amb actualització parcial

En els `PUT`, un camp absent (`null`) significa «no canviar». El camp `privat` és de tipus `Boolean` a la capa DTO. En una versió anterior era un `boolean` primitiu, i això feia que un `PUT` sense `privat` deixés el recurs públic. Ara es manté el valor original.

### 3.7. Esborrat d'eines vinculades

`DELETE /tool/{id}` primer treu l'eina de tots els prompts que la usen (`:tool MEMBER OF p.tools`) i després l'esborra. Així no falla la clau forània de `PROMPT_TOOL` i no es produeix un error 500.

### 3.8. Capa DTO i ús d'entitats

Els endpoints no retornen les entitats JPA directament. Les respostes i les peticions passen per `PromptDTO`, `ToolDTO`, `CustomerRef` i `ToolRef`. Això evita exposar camps interns, permet projeccions per a anònims i deixa la validació de les peticions en un lloc clar.

### 3.9. Autenticació compartida

La lògica de HTTP Basic es troba a `AuthUtil.authenticate(headers, em)`. Abans, cada recurs tenia una còpia del mètode `isAuthenticated`. La separació es fa pel primer `:`, així les contrasenyes poden contenir `:`.

### 3.10. Restos de la plantilla eliminats

S'han eliminat les classes que no formaven part de l'enunciat: `Comment`, `Topic`, `CommentFacadeREST`, `Credentials` i `JsonbContextResolver`. Aquest últim configurava la impressió amb sagnat de JSON-B. Sense ell, les respostes es retornen en JSON compacte, que és vàlid per a l'API.

### 3.11. Càrrega inicial de dades (`install.jsp`)

El script comprova primer si `CUSTOMER` té files. Si en té, no insereix res i ho indica. Si la base és buida, insereix els usuaris, les eines, els prompts i les relacions. Els errors de SQL es mostren amb el missatge real.

### 3.12. Ampliacions opcionals implementades

* `PUT /rest/api/v1/prompt/{id}` (modificació de prompts).
* `PUT /rest/api/v1/prompt/{id}/tools` (actualització de les eines associades).
* `PUT /rest/api/v1/tool/{id}` (modificació d'eines).
* `DELETE /rest/api/v1/tool/{id}` (esborrat d'eines, amb desvinculació prèvia).
* `PUT /rest/api/v1/customer/{id}` (modificació del perfil propi).
* Codis HTTP: `201 Created` amb `id` i `Location`, `400 Bad Request` amb missatge JSON, `401`, `403` i `404`.

**Canvi de contrasenya:** `PUT /customer/{id}` rep un `CustomerUpdateDTO` (no l'entitat `Customer`), perquè `Customer.pass` és `@JsonbTransient` i no es llegeix del JSON. Per canviar la contrasenya cal enviar `pass` (nova) i `passActual` (l'actual); si `passActual` no coincideix, `403 Forbidden`. El nom d'usuari no es pot repetir (`400 Bad Request`). La resposta retorna un `CustomerRef`, sense contrasenya.

**Limitació coneguda:** les contrasenyes es guarden en text pla. Un sistema real hauria de guardar-ne un hash.

---

## 4. Jocs de Proves

### 4.1. Col·lecció de Postman

El fitxer `SOB_Prac1_Postman_v2.json` conté **58 peticions** organitzades en quatre carpetes, que s'han d'executar en ordre:

| Carpeta | Peticions | Què verifica |
| :--- | :---: | :--- |
| 1. Customers | 6 | Llistat sense contrasenyes, HATEOAS, cerca per usuari, 404, 401 sense auth i 403 per modificar un altre perfil. |
| 2. Tools | 21 | Ordenació, filtres `language` i `author`, projecció d'eines privades, 401, 403 per autoria, 400 per validació, 201, PUT sense `privat` que manté la privacitat, DELETE propi, DELETE d'eina vinculada a un prompt sense error 500. |
| 3. Prompts | 21 | Ordenació, filtres `tag` i `author`, projecció de prompts privats, 401 i 404, validacions de `POST` (títol, plantilla, autor, eines), 403 per autoria, PUT sense `privat` i PUT de les eines. |
| 4. Autenticació | 10 | Contrasenya incorrecta (403) i usuari inexistent (401). Canvi de contrasenya: sense `passActual` o amb `passActual` incorrecta (403), canvi correcte (200, sense contrasenya a la resposta), contrasenya antiga rebutjada (403), nova acceptada (200), nom d'usuari duplicat (400) i restauració de la contrasenya original. |

Les variables `newToolId`, `linkedToolId` i `newPromptId` es completen durant l'execució. Els usuaris de prova són `sob/sob` (obligatori), `lucas/lucas123` i `adrian/adrian123`.

### 4.2. Resultat de l'execució

S'ha executat un script que reprodueix les 58 peticions contra el servidor local (GlassFish 6.2.1, base de dades `sob_grup_06` carregada des de `install.jsp`):

* **58 de 58** peticions retornen el codi HTTP esperat.
* La col·lecció s'ha executat amb Postman (*Collection Runner*) i **no ha donat cap error** a les aserts `pm.test`.

Aquesta execució ha deixat un prompt de prova (`Prova Postman editada`, de `lucas`) perquè l'API no ofereix `DELETE` per a prompts.

### 4.3. Casos de prova més rellevants

| Mètode | Endpoint | Cas | Codi esperat |
| :--- | :--- | :--- | :---: |
| `GET` | `/customer` | Llistat sense contrasenya | `200` |
| `GET` | `/customer/9999` | Usuari inexistent | `404` |
| `GET` | `/tool/2` | Eina privada sense login | `401` |
| `GET` | `/tool/2` (sob) | Eina privada amb login | `200` |
| `POST` | `/tool` | Sense credencials | `401` |
| `POST` | `/tool` | Autor diferent a l'usuari autenticat | `403` |
| `POST` | `/tool` | Nom o codi buits | `400` |
| `PUT` | `/tool/{id}` | Sense `privat` (manté privada) | `200` |
| `PUT` | `/tool/1` (lucas) | Usuari que no és l'autor | `403` |
| `DELETE` | `/tool/{id}` | Eina vinculada a un prompt | `200` |
| `POST` | `/prompt` | Eina inexistent | `400` |
| `GET` | `/prompt/{id}` | Prompt privat anònim | `401` |
| `PUT` | `/prompt/{id}` | Sense `privat` (manté privat) | `200` |
| `PUT` | `/prompt/{id}/tools` | Eina inexistent | `400` |
| Auth | `PUT /customer/2` | Contrasenya incorrecta | `403` |

---

## 5. Conclusions

1. S'ha construït una **API REST versionada** (`/rest/api/v1`) amb Jakarta EE 9.1 i GlassFish 6.2.1, amb JSON com a format de dades.
2. El filtratge es delega al motor relacional amb **JPQL**, sense carregar dades a memòria per filtrar-les en Java.
3. La separació entre **autenticació** (qui ets) i **autorització** (què pots fer) és clau: un usuari autenticat no pot modificar recursos d'un altre.
4. La capa **DTO** i les projeccions per a anònims han aclarit el contracte de l'API i han evitat exposar entitats i contrasenyes.
5. La prova automatitzada ha trobat errors reals que s'han corregit: un `PUT` que feia públics els recursos privats, un `DELETE` que fallava amb error 500 per la clau forània, i la càrrega inicial que duplicava dades.

---

## 6. Manual d'Instal·lació i Posada en Funcionament

### Pas 1: Obrir el projecte a NetBeans

1. Obriu Apache NetBeans 18.
2. Aneu a **File → Open Project…** i seleccioneu la carpeta `projecte`.
3. Si NetBeans avisa que el servidor no està ben configurat, feu clic dret sobre el projecte → **Resolve Missing Server Problem** i trieu GlassFish 6.2.1.

### Pas 2: Iniciar els serveis

1. A la pestanya **Services**:
   * **Databases → Java DB → Start Server** (port `1527`).
   * **Servers → GlassFish Server → Start** (port `8080`).

### Pas 3: Desplegar la pràctica

1. A la pestanya **Projects**, clic dret sobre **projecte → Run** (o **F6**).
2. El servidor compila el codi, crea el *connection pool* cap a `sob_grup_06` i desplega el WAR.

### Pas 4: Carregar les dades inicials (opcional)

1. Accediu a `http://localhost:8080/projecte/install.jsp`.
2. Si la base de dades ja té clients, no es carrega res. Si és buida, es carreguen:
   * Usuaris: `sob`/`sob` (obligatori), `lucas`/`lucas123`, `adrian`/`adrian123`.
   * Eines, prompts, etiquetes i relacions d'exemple, amb prompts públics i privats.

### Pas 5: Executar les proves amb Postman

1. A Postman: **Import** → seleccioneu `SOB_Prac1_Postman_v2.json`.
2. Feu clic dret sobre la col·lecció → **Run collection**.
3. Executeu-la completa, en l'ordre de les carpetes. Les variables es completen automàticament.
4. Els resultats esperats són els de la secció 4.2.

### Pas 6: Client REST i joc de proves

El client REST és la col·lecció de Postman de l'apartat anterior. No cal cap altra eina.
