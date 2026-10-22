#!/usr/bin/env sh
set -eu

if [ "$#" -ne 2 ]; then
  echo "usage: $0 <repository-name> <image-tag>" >&2
  exit 2
fi

repository=$1
image_tag=$2

image_count=$(aws ecr batch-get-image \
  --repository-name "$repository" \
  --image-ids "imageTag=$image_tag" \
  --query 'length(images)' \
  --output text)

case "$image_count" in
  0) printf 'false\n' ;;
  1) printf 'true\n' ;;
  *)
    echo "unexpected ECR image count for $repository:$image_tag: $image_count" >&2
    exit 1
    ;;
esac
