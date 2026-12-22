# node:24-alpine
FROM node@sha256:deb5d6677935319519001805859a80efb24b45a7e9e291f574809f3b938eba6f AS build
WORKDIR /workspace

RUN npm install --global --ignore-scripts pnpm@12.30.1

COPY package.json pnpm-lock.yaml pnpm-workspace.yaml turbo.json ./
COPY apps/api/package.json ./apps/api/package.json
COPY apps/web/package.json ./apps/web/package.json
RUN --mount=type=cache,id=pnpm,target=/root/.local/share/pnpm/store \
    pnpm install --frozen-lockfile

COPY . .
RUN pnpm exec oxfmt --check \
    && pnpm --filter @SSE-Notes/web lint \
    && pnpm --filter @SSE-Notes/web build

# nginx/nginx-unprivileged:1.30-alpine-slim
FROM nginx/nginx-unprivileged@sha256:68069c02fe0c6c463c156022a2f082488504adef547c2423e94e01e1d92646fd
# Update packages (busybox CVE)
USER root
RUN apk upgrade --no-cache

COPY apps/web/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /workspace/apps/web/dist /usr/share/nginx/html

USER 101
EXPOSE 8080
