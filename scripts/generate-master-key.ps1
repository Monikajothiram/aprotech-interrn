# Generates a cryptographically secure 256-bit (32-byte) AES master key encoded in Base64.
$bytes = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$key = [Convert]::ToBase64String($bytes)
Write-Output "SMARTVAULT_MASTER_KEY=$key"
Write-Output "Keep this key strictly secret and back it up separately from the database and storage volumes."
