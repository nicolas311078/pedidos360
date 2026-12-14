#!/bin/bash
# user-data Pedidos360 (EFT) - EC2 que levanta TODO el stack con docker-compose:
# PostgreSQL, cluster RabbitMQ (2 nodos), Kafka (3 ZooKeeper + 3 brokers),
# Kafka UI, microservicios, BFF y frontend (nginx).
# El codigo y el .env se descargan de un bucket S3 privado de la cuenta.
# IMPORTANTE (Windows): lanzar con AWS_CLI_FILE_ENCODING=UTF-8, o AWS CLI lee este
# archivo como cp1252 y los acentos del seed del catalogo quedan como 'AzÃºcar'.
exec > /var/log/user-data.log 2>&1
set -ex

BUCKET=pedidos360-deploy-351415935463
API_URL=https://2rqx8zxun4.execute-api.us-east-1.amazonaws.com/prod
ALB_URL=http://pedidos360-alb-1760678330.us-east-1.elb.amazonaws.com
APP_DIR=/opt/pedidos360

# ---------- Swap (Kafka + 5 JVM en 8 GB) ----------
if [ ! -f /swapfile ]; then
  fallocate -l 4G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
  echo "/swapfile swap swap defaults 0 0" >> /etc/fstab
fi

# ---------- Docker + Compose + Buildx ----------
dnf install -y -q docker
systemctl enable --now docker
usermod -aG docker ec2-user
mkdir -p /usr/local/lib/docker/cli-plugins
curl -fsSL https://github.com/docker/compose/releases/latest/download/docker-compose-linux-x86_64 \
  -o /usr/local/lib/docker/cli-plugins/docker-compose
BUILDX_TAG=$(curl -fsSL https://api.github.com/repos/docker/buildx/releases/latest | grep -m1 '"tag_name"' | cut -d'"' -f4)
curl -fsSL "https://github.com/docker/buildx/releases/download/${BUILDX_TAG}/buildx-${BUILDX_TAG}.linux-amd64" \
  -o /usr/local/lib/docker/cli-plugins/docker-buildx
chmod +x /usr/local/lib/docker/cli-plugins/docker-compose /usr/local/lib/docker/cli-plugins/docker-buildx
docker compose version

# ---------- Codigo y variables ----------
mkdir -p $APP_DIR && cd $APP_DIR
aws s3 cp s3://$BUCKET/pedidos360-src.tgz /tmp/src.tgz
tar -xzf /tmp/src.tgz -C $APP_DIR
aws s3 cp s3://$BUCKET/app.env $APP_DIR/.env
sed -i 's/\r$//' $APP_DIR/.env
# URLs publicas de la nube (reemplazan las de localhost)
sed -i -E '/^(AZURE_REDIRECT_URI|GOOGLE_REDIRECT_URI|SPA_BASE_URL|BFF_PUBLIC_BASE|VITE_PUBLIC_BFF_URL|VITE_BFF_URL)=/d' $APP_DIR/.env
# El .env puede no terminar en salto de linea: sin este echo la primera
# variable agregada quedaria pegada a la ultima linea y no se leeria.
echo >> $APP_DIR/.env
cat >> $APP_DIR/.env <<ENVEOF
AZURE_REDIRECT_URI=$API_URL/login/oauth2/code/azure
GOOGLE_REDIRECT_URI=$API_URL/login/oauth2/code/google
SPA_BASE_URL=$ALB_URL
BFF_PUBLIC_BASE=$API_URL
VITE_PUBLIC_BFF_URL=$API_URL
ENVEOF
chown -R ec2-user:ec2-user $APP_DIR

# ---------- Build y arranque con docker-compose ----------
COMPOSE="docker compose -f docker-compose.yml -f aws/docker-compose.aws.yml"
$COMPOSE build
$COMPOSE up -d || (sleep 20 && $COMPOSE up -d)

# ---------- Esperar BFF ----------
for i in $(seq 1 90); do
  if curl -sf http://localhost:8080/api/catalog/products >/dev/null 2>&1; then
    echo "BFF listo tras $i intentos"; break
  fi
  sleep 5
done

# ---------- Seed catálogo ----------
docker exec -e PGCLIENTENCODING=UTF8 pedidos360-db psql -U postgres -d catalog_db -v ON_ERROR_STOP=1 -c "
INSERT INTO categories (name) VALUES ('Bebidas'),('Abarrotes'),('Snacks'),('Limpieza'),('Tecnología') ON CONFLICT (name) DO NOTHING;
WITH cat AS (SELECT id, name FROM categories)
INSERT INTO products (name, description, price, stock, category_id)
SELECT v.name, v.description, v.price, v.stock, c.id
FROM (VALUES
  ('Coca-Cola 1.5L','Bebida gaseosa sabor cola, botella retornable 1.5 litros',2500,48),
  ('Agua mineral 600ml','Agua purificada sin gas, botella 600 ml',1000,100),
  ('Jugo natural 1L','Jugo de naranja 100% natural, envase 1 litro',1800,35),
  ('Arroz grado 1 1kg','Arroz de grano largo, bolsa 1 kg',1200,80),
  ('Fideos tallarines 500g','Pasta de sémola de trigo, paquete 500 g',900,90),
  ('Aceite vegetal 1L','Aceite mezcla para cocina, botella 1 litro',3000,60),
  ('Harina sin polvos 1kg','Harina de trigo para repostería, bolsa 1 kg',1100,45),
  ('Azúcar blanca 1kg','Azúcar refinada, bolsa 1 kg',1300,70),
  ('Papas fritas 160g','Snack de papas fritas sabor original, bolsa 160 g',1500,55),
  ('Galletas de chocolate 200g','Galletas rellenas sabor chocolate, paquete 200 g',900,65),
  ('Chocolate barra 100g','Chocolate con leche, barra 100 g',2000,40),
  ('Maní salado 150g','Maní tostado con sal, bolsa 150 g',1200,50),
  ('Detergente líquido 3L','Detergente para ropa concentrado, botella 3 litros',3500,25),
  ('Cloro gel 1L','Lavanda/perfumado, botella 1 litro',1800,30),
  ('Jabón líquido manos 250ml','Jabón antibacterial para manos, dispensador 250 ml',2200,38),
  ('Audífonos Bluetooth','Audífonos inalámbricos con estuche de carga',15000,15),
  ('Mouse inalámbrico','Mouse óptico 2.4GHz, compatible USB',12000,20),
  ('Pendrive USB 64GB','Memoria USB 3.0, 64 GB',8000,28)
) AS v(name, description, price, stock)
JOIN cat c ON c.name = CASE
  WHEN v.name IN ('Coca-Cola 1.5L','Agua mineral 600ml','Jugo natural 1L') THEN 'Bebidas'
  WHEN v.name IN ('Arroz grado 1 1kg','Fideos tallarines 500g','Aceite vegetal 1L','Harina sin polvos 1kg','Azúcar blanca 1kg') THEN 'Abarrotes'
  WHEN v.name IN ('Papas fritas 160g','Galletas de chocolate 200g','Chocolate barra 100g','Maní salado 150g') THEN 'Snacks'
  WHEN v.name IN ('Detergente líquido 3L','Cloro gel 1L','Jabón líquido manos 250ml') THEN 'Limpieza'
  ELSE 'Tecnología'
END;" || echo "seed catálogo: ya aplicado"

$COMPOSE ps
echo "=== DESPLIEGUE DOCKER-COMPOSE COMPLETADO ==="
