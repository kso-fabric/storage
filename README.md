# storage

[![Validation](https://img.shields.io/github/actions/workflow/status/kso-fabric/storage/validate.yml?event=pull_request&label=validation&style=flat&logo=githubactions&logoColor=white)](https://github.com/kso-fabric/storage/actions/workflows/validate.yml) [![Release](https://img.shields.io/github/actions/workflow/status/kso-fabric/storage/release.yml?branch=main&label=release&style=flat&logo=githubactions&logoColor=white)](https://github.com/kso-fabric/storage/actions/workflows/release.yml) [![Release version](https://img.shields.io/github/v/tag/kso-fabric/storage?sort=semver&filter=v%2A.%2A.%2A&label=version&color=b91c1c&style=flat)](https://github.com/kso-fabric/storage/tags) [![API spec](https://img.shields.io/badge/dynamic/yaml?url=https%3A%2F%2Fraw.githubusercontent.com%2Fkso-fabric%2Fdocs%2Fmain%2Fopenapi%2Fstorage%2Fsrc%2Fopenapi.yaml&query=%24.info.version&label=API%20spec&color=1d4ed8&style=flat)](https://github.com/kso-fabric/docs/blob/main/openapi/storage/src/openapi.yaml) ![Java: 25](https://img.shields.io/badge/Java-25-b45309?style=flat) ![Spring Boot: 4.1.1](https://img.shields.io/badge/Spring%20Boot-4.1.1-43853d?style=flat&logo=springboot&logoColor=white) ![Distribution: Docker](https://img.shields.io/badge/Distribution-Docker-2496ed?style=flat&logo=docker&logoColor=white)

## Test containers environment

- install Docker Desktop
- in Docker Desktop
  - Settings -> General
    - turn on `Choose Virtual Machine Manager (VMM)` -> `WSL 2`
  - Settings -> Resources -> WSL Integration
    - allow installed WSL

## Deployment

Login - https://github.com/settings/tokens

```bash
docker login ghcr.io -u GITHUB_USERNAME
#  password -> PERSONAL_TOKEN
```

```bash
mvn clean package
docker build -t fabric-storage:local .

# list local images
docker image ls

# tag local
docker tag fabric-storage:local ghcr.io/kso-fabric/storage:0.1.0
docker tag fabric-storage:local ghcr.io/kso-fabric/storage:latest

# push
docker push ghcr.io/kso-fabric/storage:0.1.0
docker push ghcr.io/kso-fabric/storage:latest

# pull
docker pull ghcr.io/kso-fabric/storage:0.1.0

# validate architecture
docker image inspect fabric-storage:local --format '{{.Os}}/{{.Architecture}}'
```

Packges - https://github.com/orgs/kso-fabric/packages

## Install Java SDK on WSL 

```bash
# in WSL
sudo apt install unzip zip
curl -s "https://get.sdkman.io" | bash
source "$HOME/.sdkman/bin/sdkman-init.sh"

sdk list java # choose sdk
sdk install java 25.0.5.1+2-tem # identifier for example
```

If `java -version` does not work open `~/.bashrc` and add to end 
(`SDKMAN` part may be already in):

```bash
# Sdkman
export SDKMAN_DIR="$HOME/.sdkman"
[[ -s "$HOME/.sdkman/bin/sdkman-init.sh" ]] && source "$HOME/.sdkman/bin/sdkman-init.sh"

# Java
export JAVA_HOME="$HOME/.sdkman/candidates/java/current"
export PATH="$JAVA_HOME/bin:$PATH"
```



