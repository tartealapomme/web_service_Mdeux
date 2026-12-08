# Installe grpcurl si besoin, lance "mvn verify", demarre les 3 services, rejoue la recette (scenarios 1 a 11).
# Tout est ecrit dans recette-log.txt (a cote de ce script). ASCII uniquement (PowerShell 5.1).
$ErrorActionPreference = "Continue"
# JSON envoye a grpcurl par le pipe : UTF-8 SANS BOM (sinon "invalid character 'i' looking for beginning of value")
$OutputEncoding = New-Object System.Text.UTF8Encoding $false
$racine = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $racine
$log = Join-Path $racine "recette-log.txt"
$logsServices = Join-Path $racine "logs-services"
New-Item -ItemType Directory -Force -Path $logsServices | Out-Null
Start-Transcript -Path $log -Force | Out-Null

function Titre($t) { Write-Host ""; Write-Host "=================== $t ===================" }

function Arreter-Port($port) {
    Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue |
        ForEach-Object { taskkill /PID $_.OwningProcess /T /F 2>&1 | Out-Null }
}

function Attendre-Port($port, $secondes) {
    $fin = (Get-Date).AddSeconds($secondes)
    while ((Get-Date) -lt $fin) {
        if (Test-NetConnection -ComputerName localhost -Port $port -InformationLevel Quiet -WarningAction SilentlyContinue) { return $true }
        Start-Sleep -Seconds 2
    }
    return $false
}

function Demarrer-Service($nom, $port) {
    Arreter-Port $port
    $dossier = Join-Path $racine $nom
    Start-Process -FilePath "cmd.exe" -ArgumentList "/c mvn -q spring-boot:run > `"$logsServices\$nom.log`" 2>&1" -WorkingDirectory $dossier -WindowStyle Minimized | Out-Null
}

$global:grpcurl = "grpcurl"
function Appel($json, $port, $methode) {
    if ($json) {
        # Le pipe PowerShell 5.1 -> exe ajoute un BOM : on passe par un fichier UTF-8 sans BOM redirige par cmd.
        $tmp = Join-Path $env:TEMP "grpcurl-requete.json"
        [IO.File]::WriteAllText($tmp, $json, (New-Object System.Text.UTF8Encoding $false))
        $sortie = cmd /c "`"$global:grpcurl`" -plaintext -d @ localhost:$port $methode < `"$tmp`" 2>&1"
    }
    else { $sortie = & $global:grpcurl -plaintext "localhost:$port" $methode 2>&1 }
    $sortie | ForEach-Object { Write-Host $_ }
    return ($sortie -join "`n")
}

# ---------- 0. Outils ----------
Titre "0. Outils"
java -version 2>&1 | ForEach-Object { Write-Host $_ }
if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    Write-Host "mvn introuvable : telechargement de Maven 3.9.9 (portable)"
    $dest = Join-Path $env:LOCALAPPDATA "maven-portable"
    New-Item -ItemType Directory -Force -Path $dest | Out-Null
    $zip = Join-Path $dest "maven.zip"
    Invoke-WebRequest -Uri "https://archive.apache.org/dist/maven/maven-3/3.9.9/binaries/apache-maven-3.9.9-bin.zip" -OutFile $zip
    Expand-Archive -Path $zip -DestinationPath $dest -Force
    $env:PATH = "$dest\apache-maven-3.9.9\bin;$env:PATH"
}
mvn -v 2>&1 | ForEach-Object { Write-Host $_ }

if (-not (Get-Command grpcurl -ErrorAction SilentlyContinue)) {
    Write-Host "grpcurl introuvable : installation"
    $dest = Join-Path $env:LOCALAPPDATA "grpcurl"
    New-Item -ItemType Directory -Force -Path $dest | Out-Null
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $release = Invoke-RestMethod -Uri "https://api.github.com/repos/fullstorydev/grpcurl/releases/latest" -Headers @{ "User-Agent" = "tp-grpc" }
    $asset = $release.assets | Where-Object { $_.name -like "*windows_x86_64.zip" } | Select-Object -First 1
    $zip = Join-Path $dest $asset.name
    Invoke-WebRequest -Uri $asset.browser_download_url -OutFile $zip
    Expand-Archive -Path $zip -DestinationPath $dest -Force
    $env:PATH = "$dest;$env:PATH"
}
grpcurl -version 2>&1 | ForEach-Object { Write-Host $_ }

# ---------- 1. mvn verify ----------
Titre "1. mvn verify"
mvn verify 2>&1 | Tee-Object -FilePath (Join-Path $racine "mvn-verify.log") | ForEach-Object { Write-Host $_ }
$mvnOk = ($LASTEXITCODE -eq 0)
Write-Host "RESULTAT mvn verify : $(if ($mvnOk) { 'SUCCES' } else { 'ECHEC (voir mvn-verify.log)' })"
if (-not $mvnOk) { Write-Host "Arret : la recette ne peut pas tourner."; Stop-Transcript | Out-Null; exit 1 }

# ---------- 2. Demarrage ----------
Titre "2. Demarrage des services"
Demarrer-Service "catalog-service" 9091
Demarrer-Service "inventory-service" 9092
Demarrer-Service "order-service" 9093
foreach ($p in 9091, 9092, 9093) {
    $ok = Attendre-Port $p 180
    Write-Host "port $p : $(if ($ok) { 'ouvert' } else { 'NON OUVERT (voir logs-services)' })"
    if (-not $ok) { Stop-Transcript | Out-Null; exit 2 }
}
Start-Sleep -Seconds 3

# ---------- 3. Recette ----------
Titre "Scenario 1 : decouverte (reflexion)"
Appel $null 9091 "list" | Out-Null
Appel $null 9092 "list" | Out-Null
Appel $null 9093 "list" | Out-Null

Titre "Scenario 2 : lister les livres (attendu : 2 produits)"
Appel '{"category":"CATEGORY_BOOK"}' 9091 "shop.catalog.v1.CatalogService/ListProducts" | Out-Null

Titre "Scenario 3 : reapprovisionner (attendu : 3 lignes, 15 unites, ELEC-002=8, NEW-001=7)"
Appel "{`"sku`":`"ELEC-002`",`"quantity`":5}`n{`"sku`":`"ELEC-002`",`"quantity`":3}`n{`"sku`":`"NEW-001`",`"quantity`":7}" 9092 "shop.inventory.v1.InventoryService/Restock" | Out-Null

Titre "Scenario 4 : commande 2xBOOK-001 + 1xELEC-001 (attendu : total 15570, stock BOOK-001 = 8)"
$cmd = Appel '{"customer":"alice","lines":[{"sku":"BOOK-001","quantity":2},{"sku":"ELEC-001","quantity":1}]}' 9093 "shop.order.v1.OrderService/CreateOrder"
Appel '{"sku":"BOOK-001"}' 9092 "shop.inventory.v1.InventoryService/GetStock" | Out-Null
$id = ($cmd | ConvertFrom-Json -ErrorAction SilentlyContinue).order_id

Titre "Scenario 5 : relire la commande $id (attendu : identique)"
Appel "{`"order_id`":`"$id`"}" 9093 "shop.order.v1.OrderService/GetOrder" | Out-Null

Titre "Scenario 6 : reference inconnue (attendu : NotFound, catalog-service)"
Appel '{"customer":"alice","lines":[{"sku":"NOPE","quantity":1}]}' 9093 "shop.order.v1.OrderService/CreateOrder" | Out-Null

Titre "Scenario 7 : 1xBOOK-001 + 5xBOOK-002 (attendu : FailedPrecondition, stock BOOK-001 toujours 8)"
Appel '{"customer":"alice","lines":[{"sku":"BOOK-001","quantity":1},{"sku":"BOOK-002","quantity":5}]}' 9093 "shop.order.v1.OrderService/CreateOrder" | Out-Null
Appel '{"sku":"BOOK-001"}' 9092 "shop.inventory.v1.InventoryService/GetStock" | Out-Null

Titre "Scenario 8 : commande sans ligne (attendu : InvalidArgument)"
Appel '{"customer":"alice"}' 9093 "shop.order.v1.OrderService/CreateOrder" | Out-Null

Titre "Scenario 9 : lot valide / invalide / valide (attendu : succes, erreur, succes)"
Appel "{`"customer`":`"alice`",`"lines`":[{`"sku`":`"CLOT-001`",`"quantity`":1}]}`n{`"customer`":`"bob`",`"lines`":[{`"sku`":`"NOPE`",`"quantity`":1}]}`n{`"customer`":`"carol`",`"lines`":[{`"sku`":`"CLOT-001`",`"quantity`":1}]}" 9093 "shop.order.v1.OrderService/PlaceOrders" | Out-Null

Titre "Scenario 10 : catalogue arrete (attendu : Unavailable)"
Arreter-Port 9091
Start-Sleep -Seconds 3
Appel '{"customer":"alice","lines":[{"sku":"BOOK-001","quantity":1}]}' 9093 "shop.order.v1.OrderService/CreateOrder" | Out-Null

Titre "Scenario 11 : catalogue lent 3 s (attendu : DeadlineExceeded apres ~2 s)"
$env:CATALOG_ARTIFICIAL_DELAY = "3s"
Demarrer-Service "catalog-service" 9091
if (Attendre-Port 9091 180) {
    Start-Sleep -Seconds 3
    $chrono = [Diagnostics.Stopwatch]::StartNew()
    Appel '{"customer":"alice","lines":[{"sku":"BOOK-001","quantity":1}]}' 9093 "shop.order.v1.OrderService/CreateOrder" | Out-Null
    $chrono.Stop()
    Write-Host "Duree de l'appel : $([math]::Round($chrono.Elapsed.TotalSeconds, 2)) s"
} else { Write-Host "catalogue lent : demarrage impossible" }
Remove-Item Env:CATALOG_ARTIFICIAL_DELAY -ErrorAction SilentlyContinue

# ---------- 4. Nettoyage ----------
Titre "Arret des services"
foreach ($p in 9091, 9092, 9093) { Arreter-Port $p }
Write-Host "TERMINE"
Stop-Transcript | Out-Null
