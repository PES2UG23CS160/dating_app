FROM node:22-alpine
RUN apk add --no-cache chromium
WORKDIR /tests
RUN npm install playwright@1.58.2
COPY journey.cjs commerce.cjs business.cjs catalogue.cjs ./
ENV UNFOLD_URL=http://frontend
CMD ["sh","-c","node journey.cjs && node catalogue.cjs"]
