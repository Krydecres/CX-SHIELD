<#
.SYNOPSIS
    Gửi một thông báo đẩy thử cho E35.2 (X6-01).

.DESCRIPTION
    Đọc backend/.env rồi ghi một dòng vào bảng push_notifications. Backend quét
    hàng đợi mỗi 60 giây và đẩy qua FCM, nên thông báo tới máy chậm tối đa một
    phút.

    Mặc định không đặt source_type / source_id, nên gửi lại bao nhiêu lần cũng
    được. Bảng có chỉ mục chống trùng trên (source_type, source_id, user_id):
    nếu đặt source_id cố định thì lần gửi thứ hai sẽ bị chặn với mã 409.

.EXAMPLE
    .\send-test-push.ps1 -Wait

.EXAMPLE
    .\send-test-push.ps1 -Title "Danh gia moi" -Body "Khach vua cham 4 sao" -Priority NORMAL -DeepLink "/reviews" -Wait
#>
[CmdletBinding()]
param(
    [string]$Title = 'Khach vua cham 2 sao',
    [string]$Body = 'Ban co 15 phut de xu ly - chi nhanh Quan 1',
    [ValidateSet('URGENT', 'NORMAL')]
    [string]$Priority = 'URGENT',
    [string]$DeepLink = '/complaints/e3520000-0000-4000-8000-000000000003',
    [string]$UserId,
    [string]$BusinessId = '84aff84d-575a-453a-990a-8a69694fc1db',
    [switch]$Wait
)

$ErrorActionPreference = 'Stop'

$envFile = Join-Path (Split-Path -Parent $PSScriptRoot) '.env'
if (-not (Test-Path $envFile)) {
    throw "Khong tim thay $envFile - chay script tu thu muc backend\scripts."
}

$cfg = @{}
foreach ($line in Get-Content $envFile) {
    if ($line -match '^\s*([A-Za-z0-9_.]+)\s*=\s*(.+)$') {
        $cfg[$matches[1]] = $matches[2].Trim()
    }
}

$Url = $cfg['SUPABASE_URL']
$Srv = $cfg['SUPABASE_SERVICE_ROLE_KEY']
if (-not $Url -or -not $Srv) {
    throw 'Thieu SUPABASE_URL hoac SUPABASE_SERVICE_ROLE_KEY trong .env'
}

# User-Agent riêng là bắt buộc: mặc định .NET gửi UA giống trình duyệt và Supabase
# chặn bằng "Forbidden use of secret API key in browser".
$headers = @{ apikey = $Srv; Authorization = "Bearer $Srv" }

# Không truyền -UserId thì lấy thiết bị còn hiệu lực hoạt động gần nhất.
if (-not $UserId) {
    $devices = Invoke-RestMethod "$Url/rest/v1/push_devices?select=user_id,push_token,revoked_at&order=last_active_at.desc&limit=5" -Headers $headers -UserAgent 'cx-shield-cli'
    $alive = @($devices) | Where-Object { -not $_.revoked_at -and $_.push_token } | Select-Object -First 1
    if (-not $alive) {
        throw 'Chua co thiet bi nao dang ky. Mo app tren dien thoai va dang nhap truoc.'
    }
    $UserId = $alive.user_id
}

$payload = @{
    business_id = $BusinessId
    user_id     = $UserId
    category    = 'COMPLAINT'
    priority    = $Priority
    title       = $Title
    body        = $Body
    deep_link   = $DeepLink
}

$json = $payload | ConvertTo-Json -Compress -Depth 5
$bytes = [System.Text.Encoding]::UTF8.GetBytes($json)
$created = Invoke-RestMethod -Method Post -Uri "$Url/rest/v1/push_notifications" `
    -Headers ($headers + @{ Prefer = 'return=representation' }) `
    -UserAgent 'cx-shield-cli' -Body $bytes -ContentType 'application/json'

$id = @($created)[0].id
"Da tao    : $id"
"Tieu de   : $Title"
"Uu tien   : $Priority"
"Deep link : $DeepLink"
"Luc       : $(Get-Date -Format 'HH:mm:ss')"

if (-not $Wait) {
    'Backend quet hang doi moi 60 giay. Them -Wait de xem ket qua gui.'
    return
}

'... doi backend day (toi da 90 giay)'
for ($i = 0; $i -lt 18; $i++) {
    Start-Sleep -Seconds 5
    $row = @(Invoke-RestMethod "$Url/rest/v1/push_notifications?select=pushed_at,push_error&id=eq.$id" -Headers $headers -UserAgent 'cx-shield-cli')[0]
    if ($row.pushed_at) {
        if ($row.push_error) {
            "THAT BAI  : $($row.push_error)"
        }
        else {
            "DA GUI    : $($row.pushed_at)"
        }
        return
    }
}

'Chua gui duoc sau 90 giay. Xem log backend de biet ly do.'
