<#
.SYNOPSIS
  Docker Compose ortamı için uçtan uca duman testi (spesifikasyon Bölüm 11).

.DESCRIPTION
  Tüm istekler tarayıcının kullandığı yoldan, yani web container'ındaki Nginx üzerinden gider:
    Nginx (güvenlik header'ları, SPA yönlendirmesi) -> kayıt/giriş -> ilan -> başvuru (PDF) ->
    SSE ile canlı analiz bildirimi -> 5 turluk mülakat -> rapor.
  Ayrıca Swagger'ın üretimde kapalı olduğu doğrudan API portundan kontrol edilir.
  Her çalıştırmada rastgele e-postalarla yeni kullanıcılar açılır; mevcut veriye dokunulmaz.
  AI_MOCK_ENABLED=true ile çalıştırılması önerilir (gerçek Gemini kotası harcanmaz).

.EXAMPLE
  docker compose up -d --build
  .\scripts\smoke-test.ps1 -WebUrl http://localhost:5173 -ApiUrl http://localhost:8081
#>
param(
    # Tarayıcının açtığı adres (Nginx)
    [string]$WebUrl = 'http://localhost:5173',
    # API'nin yalnızca bu bilgisayara açılan portu (Swagger kontrolü için)
    [string]$ApiUrl = 'http://localhost:8080'
)

$ErrorActionPreference = 'Stop'
# PowerShell 5.1 varsayılan olarak eski TLS/encoding ayarları kullanır; çıktı UTF-8 olsun
[Console]::OutputEncoding = [Text.Encoding]::UTF8

$script:passed = 0

# Bir kontrolün sonucunu yazar; başarısızsa testi durdurur.
function Assert-That([bool]$condition, [string]$message) {
    if (-not $condition) { throw "BAŞARISIZ: $message" }
    $script:passed++
    Write-Host "  [ok] $message" -ForegroundColor Green
}

# JSON istek gönderir. Gövde UTF-8 bayt olarak gider (PowerShell 5.1 aksi halde ANSI kodlar).
function Invoke-Json([string]$method, [string]$path, $body = $null, [string]$token = $null) {
    $headers = @{}
    if ($token) { $headers['Authorization'] = "Bearer $token" }
    $params = @{ Method = $method; Uri = "$WebUrl$path"; Headers = $headers; UseBasicParsing = $true }
    if ($null -ne $body) {
        $params['Body'] = [Text.Encoding]::UTF8.GetBytes(($body | ConvertTo-Json -Depth 5))
        $params['ContentType'] = 'application/json; charset=utf-8'
    }
    try { return Invoke-RestMethod @params }
    # Backend'in ErrorResponse gövdesi (code, message) hatanın nedenini gösterir
    catch { throw "$method $path başarısız: $($_.ErrorDetails.Message)" }
}

# PDF yüklemesi: PowerShell 5.1'de multipart desteği olmadığı için Windows'la gelen curl.exe kullanılır.
function Invoke-Upload([string]$path, [string]$token, [string[]]$fields) {
    $arguments = @('-s', '-S', '-f', '-X', 'POST', "$WebUrl$path", '-H', "Authorization: Bearer $token")
    foreach ($field in $fields) { $arguments += @('--form-string', $field) }
    $arguments += @('-F', "file=@$pdfPath;type=application/pdf")
    $json = & curl.exe @arguments
    if ($LASTEXITCODE -ne 0) { throw "Yükleme başarısız: $path (curl çıkış kodu $LASTEXITCODE)" }
    return $json | ConvertFrom-Json
}

# PDFBox'ın okuyabildiği en küçük metin PDF'ini üretir (tek sayfa, Helvetica). Depoya örnek dosya koymamak için.
function New-SmokePdf([string]$path, [string[]]$lines) {
    $text = ($lines | ForEach-Object { '(' + ($_ -replace '([\\()])', '\$1') + ') Tj T*' }) -join "`n"
    $stream = "BT /F1 11 Tf 14 TL 50 790 Td`n$text`nET"
    $objects = @(
        '<< /Type /Catalog /Pages 2 0 R >>',
        '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
        '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 5 0 R >> >> /Contents 4 0 R >>',
        "<< /Length $($stream.Length) >>`nstream`n$stream`nendstream",
        '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>'
    )
    $builder = New-Object Text.StringBuilder
    [void]$builder.Append("%PDF-1.4`n")
    $offsets = @()
    for ($i = 0; $i -lt $objects.Count; $i++) {
        $offsets += $builder.Length
        [void]$builder.Append("$($i + 1) 0 obj`n$($objects[$i])`nendobj`n")
    }
    $xref = $builder.Length
    [void]$builder.Append("xref`n0 $($objects.Count + 1)`n0000000000 65535 f `n")
    foreach ($offset in $offsets) { [void]$builder.Append(('{0:D10} 00000 n ' -f $offset) + "`n") }
    [void]$builder.Append("trailer`n<< /Size $($objects.Count + 1) /Root 1 0 R >>`nstartxref`n$xref`n%%EOF`n")
    # Yalnızca ASCII kullanıldığı için karakter sayısı = bayt sayısı; xref ofsetleri doğru kalır
    [IO.File]::WriteAllBytes($path, [Text.Encoding]::ASCII.GetBytes($builder.ToString()))
}

$runId = [Guid]::NewGuid().ToString('N').Substring(0, 8)
$password = "Smoke$($runId)1"
$pdfPath = Join-Path $env:TEMP "ai-hire-smoke-$runId.pdf"
$sseLog = Join-Path $env:TEMP "ai-hire-smoke-$runId.sse"

try {
    Write-Host "1) Nginx: statik dosyalar, SPA yönlendirmesi, güvenlik header'ları" -ForegroundColor Cyan
    $health = Invoke-WebRequest "$WebUrl/healthz" -UseBasicParsing
    Assert-That ($health.StatusCode -eq 200) 'web /healthz 200'
    $page = Invoke-WebRequest "$WebUrl/aday/basvurular/1" -UseBasicParsing
    Assert-That ($page.Content -match '<div id="root">') 'derin bağlantı index.html döner (SPA)'
    Assert-That ($page.Headers['Content-Security-Policy'] -match "default-src 'self'") 'Content-Security-Policy var'
    Assert-That ($page.Headers['X-Frame-Options'] -eq 'DENY') 'X-Frame-Options DENY'
    Assert-That ($page.Headers['Cache-Control'] -eq 'no-cache') 'index.html önbelleğe alınmaz'

    Write-Host '2) Swagger üretimde kapalı' -ForegroundColor Cyan
    $docsStatus = 0
    try { $docsStatus = (Invoke-WebRequest "$ApiUrl/v3/api-docs" -UseBasicParsing).StatusCode }
    catch { $docsStatus = [int]$_.Exception.Response.StatusCode }
    Assert-That ($docsStatus -eq 404) "API /v3/api-docs 404 (gelen: $docsStatus)"

    Write-Host '3) Kayıt, giriş ve ilan (Nginx /api proxy)' -ForegroundColor Cyan
    # ToLowerInvariant: Türkçe Windows'ta ToLower() "RECRUITER"ı "recruıter" (noktasız ı) yapar
    foreach ($role in 'RECRUITER', 'CANDIDATE') {
        [void](Invoke-Json POST '/api/auth/register' @{
            fullName = "Duman $role"; email = "smoke-$role-$runId@example.com".ToLowerInvariant(); password = $password
            role = $role; kvkkConsent = $true; talentPoolConsent = $true })
    }
    $recruiter = (Invoke-Json POST '/api/auth/login' @{ email = "smoke-recruiter-$runId@example.com"; password = $password }).token
    $candidate = (Invoke-Json POST '/api/auth/login' @{ email = "smoke-candidate-$runId@example.com"; password = $password }).token
    Assert-That ([bool]$recruiter -and [bool]$candidate) 'İK ve aday giriş yaptı'

    $job = Invoke-Json POST '/api/jobs' @{
        title = "Duman Testi Backend $runId"; companyName = 'Duman A.S.'
        description = 'Java ve Spring Boot ile REST servisleri gelistirecek, PostgreSQL ve Docker kullanacak muhendis.'
        requiredSkills = @('Java', 'Spring Boot', 'PostgreSQL', 'Docker'); minExperienceYears = 1 } $recruiter
    Assert-That ($job.id -gt 0) "ilan açıldı (id $($job.id))"

    Write-Host '4) Başvuru ve canlı analiz bildirimi (SSE, Nginx tamponlamadan iletir)' -ForegroundColor Cyan
    $ticket = (Invoke-Json POST '/api/sse/ticket' $null $candidate).ticket
    # Akış arka planda dinlenir; analiz bitince gelen olay dosyaya yazılır
    $sse = Start-Process curl.exe -NoNewWindow -PassThru -RedirectStandardOutput $sseLog `
        -ArgumentList '-s', '-N', '--max-time', '60', "$WebUrl/api/sse/subscribe?ticket=$ticket"
    Start-Sleep -Seconds 2

    New-SmokePdf $pdfPath @(
        'Duman Aday', 'Backend Gelistirici', '',
        'Deneyim: 3 yil Java ve Spring Boot ile REST API gelistirme.',
        'PostgreSQL uzerinde sorgu optimizasyonu ve indeksleme yaptim.',
        'Uygulamalari Docker ile paketleyip CI hattinda yayinladim.',
        'Projeler: siparis servisi (Spring Boot, PostgreSQL), bildirim servisi (Docker).',
        'Egitim: Bilgisayar Muhendisligi lisans.')
    # Başvurudan önce CV kontrolü: kayıt bırakmaz, ATS puanı ve şart listesi döner
    $cvCheck = Invoke-Upload '/api/applications/cv-check' $candidate @("jobId=$($job.id)")
    Assert-That ($cvCheck.ats.score -ge 0 -and $cvCheck.ats.score -le 100 -and @($cvCheck.requirements).Count -ge 3) `
        "CV kontrolü raporu döndü (ATS puanı $($cvCheck.ats.score), $(@($cvCheck.requirements).Count) şart)"

    $application = Invoke-Upload '/api/applications/apply' $candidate @("jobId=$($job.id)")
    Assert-That ($application.id -gt 0) "başvuru alındı (id $($application.id), durum $($application.status))"

    $deadline = (Get-Date).AddSeconds(60)
    do {
        Start-Sleep -Seconds 2
        $current = Invoke-Json GET "/api/applications/$($application.id)" $null $candidate
    } while ($current.status -eq 'PROCESSING' -and (Get-Date) -lt $deadline)
    Assert-That ($current.status -eq 'ANALYZED') "analiz tamamlandı (puan $($current.aiMatchScore))"

    # Olayın akıştan geçmesi için kısa süre tanınır, sonra dinleyici kapatılır
    Start-Sleep -Seconds 2
    if (-not $sse.HasExited) { $sse.Kill() }
    $events = Get-Content $sseLog -Raw -ErrorAction SilentlyContinue
    Assert-That ($events -match 'APPLICATION_ANALYZED') 'SSE ile APPLICATION_ANALYZED olayı geldi'

    Write-Host '5) Mülakat simülatörü (5 tur) ve rapor' -ForegroundColor Cyan
    $session = Invoke-Json POST "/api/interviews/start/$($application.id)" $null $candidate
    for ($turn = 1; $turn -le 5; $turn++) {
        [void](Invoke-Json POST "/api/interviews/$($session.id)/answer" @{
            turnNumber = $turn; timeSpentSeconds = 45
            answer = 'Alternatifleri karsilastirdim, olcum yaptim ve kararimi performans testleriyle dogruladim.' } $candidate)
    }
    $report = Invoke-Json GET "/api/interviews/$($session.id)" $null $candidate
    Assert-That ($report.status -eq 'COMPLETED' -and $null -ne $report.overallScore) "mülakat tamamlandı (genel puan $($report.overallScore))"

    Write-Host ''
    Write-Host "Duman testi geçti: $script:passed kontrol." -ForegroundColor Green
}
finally {
    Remove-Item $pdfPath, $sseLog -ErrorAction SilentlyContinue
}
