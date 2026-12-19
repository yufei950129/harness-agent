$names = @(
    'chat_attachments',
    'chat_groups',
    'chat_sessions',
    'custom_agents',
    'disabled_skills',
    'durable_agent_definition',
    'execution_leases',
    'file_changes',
    'kb_document',
    'kb_knowledge_base',
    'login_devices',
    'manual_skill_resources',
    'manual_skills',
    'mcp_servers',
    'skill_repositories',
    'skill_scopes',
    'trajectory_records'
)
$utf8 = New-Object System.Text.UTF8Encoding $false
$count = 0
$dirs = @(
    'harness-server/src/main/java',
    'harness-kernel/src/main/java',
    'harness-plugins/src/main/java',
    'harness-spi/src/main/java'
)
foreach ($dir in $dirs) {
    if (-not (Test-Path $dir)) { continue }
    Get-ChildItem -Path $dir -Recurse -Filter *.java | ForEach-Object {
        $text = [System.IO.File]::ReadAllText($_.FullName)
        $orig = $text
        foreach ($n in $names) {
            $pattern = '(?<![A-Za-z0-9_])' + $n + '(?![A-Za-z0-9_])'
            $text = [regex]::Replace($text, $pattern, ('t_' + $n))
        }
        $text = $text.Replace('name = "users"', 'name = "t_users"')
        if ($text -ne $orig) {
            [System.IO.File]::WriteAllText($_.FullName, $text, $utf8)
            $count++
        }
    }
}
Write-Host ("files updated: " + $count)
