# Étape 1 : compiler le site Angular
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npx ng build --configuration production

# Étape 2 : servir les fichiers statiques avec nginx
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/smartpark-frontend/browser /usr/share/nginx/html
EXPOSE 80
