# 构建文档站；加 -Push 才发布到 GitHub Pages 的 gh-pages 分支。
#
#   .\scripts\publish-docs.ps1            # 删掉旧产物后重新构建到 site/，本地预览用
#   .\scripts\publish-docs.ps1 -Push      # 构建并推送 gh-pages
#
# rsync 式的增量覆盖会留下已删除页面的残骸（例如被移除的 /requirements/），
# 所以本地构建前直接删掉 site/，保证产物与源文件一一对应。
#
# 发布前确认：远端仓库的 Pages 来源是 gh-pages 分支（Settings → Pages）。

param([switch]$Push)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$mkdocs = Join-Path $root '.venv\Scripts\mkdocs.exe'
$output = Join-Path $root 'site'

if (-not (Test-Path $mkdocs)) {
    throw "mkdocs not found: $mkdocs（先 pip install mkdocs-material）"
}

Push-Location $root
try {
    if (-not $Push) {
        if (Test-Path $output) {
            Remove-Item -Recurse -Force $output
        }
        & $mkdocs build -f mkdocs.yml --strict -d site
        "built: $output   （已清空旧产物，未推送）"
        return
    }

    & $mkdocs gh-deploy -f mkdocs.yml --strict --force -m "docs: 发布站点"
    "pushed: gh-pages"
}
finally {
    Pop-Location
}
