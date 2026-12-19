$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$apk=[IO.Compression.ZipFile]::OpenRead((Join-Path $PSScriptRoot '../SchleimOS.apk'))
try {
    $assets=$apk.Entries | Where-Object FullName -like 'assets/*'
    if($assets | Where-Object FullName -match '\.(css|js|wasm)$|/index\.html$'){throw 'TV web bundle found'}
    foreach($required in 'remote.html','settings.json','control-ice.png','navigation-ice.png','settings-ice.png'){
        if(!$apk.GetEntry("assets/$required")){throw "Missing $required"}
    }
    $dex=$apk.Entries | Where-Object FullName -match '^classes\d*\.dex$'
    if(!$dex){throw 'Missing DEX'}
    foreach($file in $dex){
        $stream=$file.Open()
        $buffer=New-Object IO.MemoryStream
        try {
            $stream.CopyTo($buffer)
            $text=[Text.Encoding]::ASCII.GetString($buffer.ToArray())
            if($text -match 'Landroid/webkit/|evaluateJavascript|addJavascriptInterface'){throw 'Browser runtime reference in DEX'}
        } finally {$stream.Dispose();$buffer.Dispose()}
    }
    Write-Output 'OK  Native launcher, no WebKit references or TV web assets'
} finally {$apk.Dispose()}
