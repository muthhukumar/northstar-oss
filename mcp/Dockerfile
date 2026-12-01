FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json tsconfig.json ./
RUN npm ci
COPY src ./src
RUN npx tsc

FROM node:22-alpine
WORKDIR /app
ENV NODE_ENV=production
COPY package.json package-lock.json ./
RUN npm ci --omit=dev && npm cache clean --force
COPY --from=build /app/dist ./dist
USER node
EXPOSE 7341
HEALTHCHECK --interval=60s --timeout=5s CMD wget -qO- http://127.0.0.1:7341/health || exit 1
CMD ["node", "dist/cli.js", "http"]
