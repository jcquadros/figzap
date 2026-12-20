# FigZap

App Android para criar figurinhas de WhatsApp a partir de foto, GIF ou vídeo.

- **Sem áudio**: vira figurinha (WebP 512×512) dentro de um pacote. Com 3 ou mais, o botão *Adicionar ao WhatsApp* manda o pacote pro WhatsApp. Suporta figurinhas paradas e animadas (até 8 s, limite de 500 KB).
- **Com áudio**: o WhatsApp só aceita som em figurinha criada pelo editor dele. O app corta o trecho do vídeo, deixa quadrado com o som original, salva em `Filmes/FigZap` e abre o WhatsApp para você finalizar.

## Baixar o APK

Cada push na `main` roda o GitHub Actions e publica o APK na aba **Releases** (tag `latest`).

## Stack

Kotlin + Jetpack Compose (Material 3), Media3 Transformer para o vídeo com som, encoder de WebP animado próprio (`WebpEncoder.kt`). Android 10+.

A chave de assinatura `app/figzap.keystore` é só para uso pessoal (permite atualizar o app sem desinstalar). Não use para publicar na Play Store.
