# One server for the whole system, with a spending limit. Nothing here is created until someone runs `terraform apply`.

terraform {
  required_version = ">= 1.10"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.75"
    }
  }
}

variable "region" {
  type    = string
  default = "us-east-1"
}

variable "alert_email" {
  description = "Gets the budget alerts"
  type        = string
}

variable "monthly_limit_usd" {
  description = "The server is stopped when this month's cost of the whole AWS account reaches this amount"
  type        = number
  default     = 70
}

variable "instance_type" {
  description = "Must be an ARM type, like the images"
  type        = string
  default     = "t4g.large"
}

provider "aws" {
  region = var.region
  default_tags {
    tags = { Project = "ecommerce-microservices" }
  }
}

# Spending limit

resource "aws_budgets_budget" "monthly" {
  name         = "ecommerce-monthly"
  budget_type  = "COST"
  time_unit    = "MONTHLY"
  limit_amount = tostring(var.monthly_limit_usd)
  limit_unit   = "USD"

  # Without this, AWS credits hide the real cost: no alert and no stop until they run out
  cost_types {
    include_credit = false
  }

  dynamic "notification" {
    for_each = { ACTUAL = 80, FORECASTED = 100 }
    content {
      notification_type          = notification.key
      threshold                  = notification.value
      threshold_type             = "PERCENTAGE"
      comparison_operator        = "GREATER_THAN"
      subscriber_email_addresses = [var.alert_email]
    }
  }
}

# Not an exact cap: AWS updates costs with hours of delay, and a stopped server still pays for its disk and address
resource "aws_budgets_budget_action" "stop_server" {
  budget_name        = aws_budgets_budget.monthly.name
  action_type        = "RUN_SSM_DOCUMENTS"
  approval_model     = "AUTOMATIC"
  notification_type  = "ACTUAL"
  execution_role_arn = aws_iam_role.budget.arn

  action_threshold {
    action_threshold_type  = "PERCENTAGE"
    action_threshold_value = 100
  }

  definition {
    ssm_action_definition {
      action_sub_type = "STOP_EC2_INSTANCES"
      instance_ids    = [aws_instance.server.id]
      region          = var.region
    }
  }

  subscriber {
    address           = var.alert_email
    subscription_type = "EMAIL"
  }

  depends_on = [aws_iam_role_policy_attachment.budget]
}

resource "aws_iam_role" "budget" {
  name = "ecommerce-budget-action"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Action    = "sts:AssumeRole"
      Principal = { Service = "budgets.amazonaws.com" }
    }]
  })
}

resource "aws_iam_role_policy_attachment" "budget" {
  role       = aws_iam_role.budget.name
  policy_arn = "arn:aws:iam::aws:policy/AWSBudgetsActions_RolePolicyForResourceAdministrationWithSSM"
}

# Network

data "aws_ec2_instance_type_offerings" "zones" {
  location_type = "availability-zone"
  filter {
    name   = "instance-type"
    values = [var.instance_type]
  }
}

resource "aws_vpc" "main" {
  cidr_block = "10.0.0.0/16"
  tags       = { Name = "ecommerce" }
}

resource "aws_subnet" "public" {
  vpc_id     = aws_vpc.main.id
  cidr_block = "10.0.0.0/24"
  # The setup script needs the internet before the fixed address is attached
  map_public_ip_on_launch = true
  # Not every zone offers every instance type
  availability_zone = sort(data.aws_ec2_instance_type_offerings.zones.locations)[0]
  tags              = { Name = "ecommerce-public" }
}

resource "aws_internet_gateway" "main" {
  vpc_id = aws_vpc.main.id
  tags   = { Name = "ecommerce" }
}

resource "aws_route_table" "public" {
  vpc_id = aws_vpc.main.id
  route {
    cidr_block = "0.0.0.0/0"
    gateway_id = aws_internet_gateway.main.id
  }
  tags = { Name = "ecommerce-public" }
}

resource "aws_route_table_association" "public" {
  subnet_id      = aws_subnet.public.id
  route_table_id = aws_route_table.public.id
}

# Never open port 22 or a tool's port here: log in and forward ports with AWS Session Manager
resource "aws_security_group" "server" {
  name        = "ecommerce-server"
  description = "Web traffic in, everything out"
  vpc_id      = aws_vpc.main.id
}

resource "aws_vpc_security_group_ingress_rule" "web" {
  for_each          = { http = 80, https = 443 }
  security_group_id = aws_security_group.server.id
  description       = each.key
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "tcp"
  from_port         = each.value
  to_port           = each.value
}

resource "aws_vpc_security_group_egress_rule" "all" {
  security_group_id = aws_security_group.server.id
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "-1"
}

# Server

data "aws_ssm_parameter" "amazon_linux" {
  name = "/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-arm64"
}

resource "aws_iam_role" "server" {
  name = "ecommerce-server"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Action    = "sts:AssumeRole"
      Principal = { Service = "ec2.amazonaws.com" }
    }]
  })
}

resource "aws_iam_role_policy_attachment" "session_manager" {
  role       = aws_iam_role.server.name
  policy_arn = "arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore"
}

resource "aws_iam_instance_profile" "server" {
  name = "ecommerce-server"
  role = aws_iam_role.server.name
}

resource "aws_instance" "server" {
  ami                     = data.aws_ssm_parameter.amazon_linux.insecure_value
  instance_type           = var.instance_type
  subnet_id               = aws_subnet.public.id
  vpc_security_group_ids  = [aws_security_group.server.id]
  iam_instance_profile    = aws_iam_instance_profile.server.name
  disable_api_termination = true

  # Under long heavy load the server slows down instead of costing extra
  credit_specification {
    cpu_credits = "standard"
  }

  # Containers sit one network hop further away, so a limit of 1 keeps them from the server's AWS permissions
  metadata_options {
    http_tokens                 = "required"
    http_put_response_hop_limit = 1
  }

  root_block_device {
    volume_type = "gp3"
    volume_size = 30
    encrypted   = true
  }

  user_data = <<-EOF
    #!/bin/bash
    set -euo pipefail
    dnf install -y docker git
    mkdir -p /usr/local/lib/docker/cli-plugins
    cd /usr/local/lib/docker/cli-plugins
    curl -fsSL -o docker-compose https://github.com/docker/compose/releases/download/v5.8.1/docker-compose-linux-aarch64
    echo "e169103deb35aa6633a78eca0a2a0658275d573dd689a33c839c71badfa00cce  docker-compose" | sha256sum -c -
    # Amazon Linux's own buildx is too old for this Compose version
    curl -fsSL -o docker-buildx https://github.com/docker/buildx/releases/download/v0.39.0/buildx-v0.39.0.linux-arm64
    echo "722cdcdfdd6f3fb943fa1ba75102d057feb18ba72aab93b1b0a8cf2b2b48a25f  docker-buildx" | sha256sum -c -
    chmod +x docker-compose docker-buildx
    # Spare memory for building images while the shop runs
    dd if=/dev/zero of=/swapfile bs=1M count=4096
    chmod 600 /swapfile
    mkswap /swapfile
    swapon /swapfile
    echo "/swapfile none swap sw 0 0" >> /etc/fstab
    systemctl enable --now docker
  EOF

  # The databases are on this disk: never let a newer AMI or an edited script replace the server
  lifecycle {
    ignore_changes = [ami, user_data]
  }

  # The alerts come first, and the server needs the internet for its setup script
  depends_on = [aws_budgets_budget.monthly, aws_route_table_association.public]
  tags       = { Name = "ecommerce" }
}

resource "aws_eip" "server" {
  domain   = "vpc"
  instance = aws_instance.server.id
  tags     = { Name = "ecommerce" }
}

output "public_ip" {
  description = "Point both domain names here"
  value       = aws_eip.server.public_ip
}

output "connect" {
  value = "aws ssm start-session --region ${var.region} --target ${aws_instance.server.id}"
}
