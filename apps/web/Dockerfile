FROM node:24-alpine AS build
WORKDIR /workspace

RUN npm install --global pnpm@12.0.0

COPY package.json pnpm-lock.yaml pnpm-workspace.yaml turbo.json ./
COPY apps/api/package.json ./apps/api/package.json
COPY apps/web/package.json ./apps/web/package.json
RUN --mount=type=cache,id=pnpm,target=/root/.local/share/pnpm/store \
    pnpm install --frozen-lockfile

COPY . .
RUN pnpm exec oxfmt --check \
    && pnpm --filter @SSE-Notes/web lint \
    && pnpm --filter @SSE-Notes/web build

FROM nginx/nginx-unprivileged:1.29-alpine
COPY apps/web/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /workspace/apps/web/dist /usr/share/nginx/html
USER 101
EXPOSE 8080
