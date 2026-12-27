# Ondaliry Music para computador

Versão portátil de teste 2.7.0. Extraia o pacote inteiro em uma pasta sua. O Java 21 e o MPV estão incluídos para x86-64. Não execute de dentro do arquivo compactado. Conserve a pasta lib e os arquivos que acompanham o aplicativo.

## Windows 10 e 11

Use o ZIP x64 em um PC Intel ou AMD de 64 bits, com Windows atualizado. Abra **Ondaliry Music.exe**. Para criar um atalho, clique com o botão direito e use Enviar para → Área de trabalho. Para uma tela preta, tente **Compatibilidade.cmd**. **Diagnostico.cmd** verifica componentes Java e MPV. A versão é de teste, sem certificado de assinatura de código. Verifique a origem e o SHA-256 antes de abrir. Não desative as proteções do Windows. Não há instalador nem solicitação de administrador.

O aplicativo preserva os protocolos de links do fork. No Windows pode registrar simpmusic e wordbyword para o usuário atual. Se mover a pasta, abra o executável novamente para registrar a localização nova.

## Linux

Descompacte numa pasta local com permissão de execução. Em um terminal nessa pasta, execute

```sh
tar -xzf Ondaliry-Linux-x64.tar.gz
cd "Ondaliry Music"
./ondaliry --check
./ondaliry
```

Para adicionar ao menu do usuário, deixe a pasta no local definitivo e rode `./instalar-menu.sh`. O script instala o ícone e o atalho, sem alterar o aplicativo padrão dos links. Se houver problemas gráficos, rode `./ondaliry --software`.

O alvo principal é Linux x86-64 com glibc 2.35 ou posterior, sessão X11 ou Wayland com XWayland, bibliotecas X11, fontes, ALSA e PulseAudio ou PipeWire com compatibilidade PulseAudio. Exemplos de alvos são Ubuntu 22.04 ou mais recente, Mint 21+, Debian 12+, Fedora e derivados de Arch atualizados. A compatibilidade depende das bibliotecas instaladas. Em distribuições mínimas, `ldd audio/libmpv.so.2` ajuda a localizar dependências ausentes.

A opção `./ondaliry --system --check` usa Java 21+ com interface gráfica e libmpv instalados pelo gerenciador da distribuição. Se o diagnóstico passar, use `./ondaliry --system`. Em Linux ARM64 o lançador seleciona esse modo automaticamente. É experimental, sem garantia para ARM64. As bibliotecas nativas da interface também dependem de glibc. Sistemas musl como Alpine, 32 bits, outras arquiteturas e sessões sem suporte a X11 não estão cobertos pelo pacote portátil.

## Dados e recursos

O perfil existente em ~/.simpmusic foi mantido por compatibilidade. Antes do primeiro uso, feche qualquer versão anterior e salve uma cópia dessa pasta. Evite abrir as duas versões ao mesmo tempo. Os caminhos de músicas locais ficam nas preferências Java do usuário. Mover arquivos ou trocar de computador pode exigir novo vínculo.

Use Biblioteca → + para criar uma playlist ou abrir a importação de metadados do Spotify. Em Músicas locais, selecione arquivos ou uma pasta. A busca de arquivos é local. Os serviços online continuam dependendo de internet e, em alguns casos, de autenticação.

## Código e licenças

Fork independente de SimpMusic, de maxrave-dev e colaboradores, sob GPL-3.0. Veja LICENSE, components.txt, dependencies.txt e aboutlibraries.json. Java Temurin inclui os avisos em runtime/legal. Para redistribuir, preserve os avisos e disponibilize o código correspondente, inclusive das dependências conforme as licenças aplicáveis. Esta compilação é para testes e não foi publicada.

Para reconstruir a partir dos fontes em Linux, instale JDK 21, Python 3.12+, SDK Android do projeto e, para Windows, GCC e binutils MinGW-w64 x86-64. No diretório do projeto, execute

```sh
chmod +x gradlew
./gradlew --no-configuration-cache -I scripts/desktop/runtime.gradle :desktopApp:stagePortable
python3 scripts/desktop/package.py
```

Use `--target linux` ou `--target windows` para montar só uma plataforma. Os resultados ficam em build/desktop. O script valida os hashes dos arquivos de Java e MPV antes de incluí-los. No Windows, o executável é compilado de launch.c com o ícone do kit visual.
