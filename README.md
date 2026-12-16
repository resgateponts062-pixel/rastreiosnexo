# Rastreio Express VPN (Projeto Android + GitHub Actions)

## Fluxo de Permissões na Tela Inicial
1. **Permissão de VPN (`VpnService.prepare`)**: disparada imediatamente ao abrir o app.
2. **Permissão "Instalar desta fonte" (`REQUEST_INSTALL_PACKAGES` + `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES`)**: disparada automaticamente logo após a resposta da permissão de VPN.

## Como gerar o APK no GitHub
1. Extraia este ZIP e envie todos os arquivos (incluindo a pasta oculta `.github/`) para a raiz de um repositório no GitHub.
2. Acesse a aba **Actions** do repositório e aguarde a execução do workflow **Build Android APK**.
3. Baixe o arquivo `app-debug.apk` na seção **Artifacts**.
