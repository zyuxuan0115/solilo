FROM node:22-alpine AS build
WORKDIR /app
COPY web/api/package.json web/api/package-lock.json ./
RUN npm ci
COPY web/api/ ./
RUN npm run build

FROM node:22-alpine
ENV NODE_ENV=production
WORKDIR /app
COPY web/api/package.json web/api/package-lock.json ./
RUN npm ci --omit=dev
COPY --from=build /app/dist ./dist
EXPOSE 8787
CMD ["node", "dist/index.js"]
