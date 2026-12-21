"""Pure-Python AWS SigV4 streaming client for path-style MinIO/S3."""

from __future__ import annotations

import dataclasses
import hashlib
import hmac
import http.client
import urllib.parse
import xml.etree.ElementTree as ET
from datetime import datetime, timezone
from pathlib import Path
from typing import BinaryIO

_CHUNK_SIZE = 1024 * 1024  # 1 MiB
_EMPTY_SHA256 = hashlib.sha256(b"").hexdigest()


class S3Error(RuntimeError):
    """Raised when an S3/MinIO request returns an unexpected HTTP status."""

    def __init__(self, status: int, message: str, body: str = "") -> None:
        super().__init__(f"S3 HTTP {status}: {message}")
        self.status = status
        self.body = body


@dataclasses.dataclass(frozen=True)
class S3Object:
    key: str
    size: int
    etag: str = ""
    last_modified: str = ""


def _hmac_sha256(key: bytes, msg: str) -> bytes:
    return hmac.new(key, msg.encode("utf-8"), hashlib.sha256).digest()


def _signing_key(secret_key: str, date_stamp: str, region: str, service: str = "s3") -> bytes:
    k_date = _hmac_sha256(("AWS4" + secret_key).encode("utf-8"), date_stamp)
    k_region = _hmac_sha256(k_date, region)
    k_service = _hmac_sha256(k_region, service)
    return _hmac_sha256(k_service, "aws4_request")


def encode_s3_key(key: str) -> str:
    """Percent-encode an S3 object key preserving '/' and unreserved chars."""
    return urllib.parse.quote(key, safe="/-_.~")


def encode_query_string(params: dict[str, str] | None) -> str:
    """Build AWS SigV4 canonical query string sorted by encoded key then value."""
    if not params:
        return ""
    pairs = [
        (
            urllib.parse.quote(str(k), safe="-_.~"),
            urllib.parse.quote(str(v), safe="-_.~"),
        )
        for k, v in params.items()
    ]
    pairs.sort(key=lambda item: (item[0], item[1]))
    return "&".join(f"{k}={v}" for k, v in pairs)


def _strip_ns(tag: str) -> str:
    if "}" in tag:
        return tag.split("}", 1)[1]
    return tag


def _child_text(elem: ET.Element, name: str) -> str | None:
    for child in elem:
        if _strip_ns(child.tag) == name:
            return child.text or ""
    return None


class S3SigV4Client:
    """Minimal, zero-dependency AWS SigV4 HTTP/HTTPS path-style S3 client."""

    def __init__(
        self,
        endpoint: str,
        access_key: str,
        secret_key: str,
        region: str = "us-east-1",
        timeout: float = 120.0,
    ) -> None:
        parsed = urllib.parse.urlparse(endpoint.rstrip("/"))
        if parsed.scheme not in ("http", "https") or not parsed.netloc:
            raise ValueError(f"Invalid S3 endpoint URL: {endpoint!r}")
        self.endpoint = endpoint.rstrip("/")
        self.scheme = parsed.scheme
        self.host = parsed.hostname or ""
        self.port = parsed.port or (443 if parsed.scheme == "https" else 80)
        self.netloc = parsed.netloc
        self.access_key = access_key
        self.secret_key = secret_key
        self.region = region or "us-east-1"
        self.timeout = timeout

    def _connect(self) -> http.client.HTTPConnection:
        if self.scheme == "https":
            return http.client.HTTPSConnection(
                self.host, self.port, timeout=self.timeout
            )
        return http.client.HTTPConnection(self.host, self.port, timeout=self.timeout)

    def sign_headers(
        self,
        method: str,
        canonical_uri: str,
        query_params: dict[str, str] | None = None,
        payload_hash: str = _EMPTY_SHA256,
        extra_headers: dict[str, str] | None = None,
        now: datetime | None = None,
    ) -> dict[str, str]:
        """Compute AWS SigV4 Authorization and required headers."""
        ts = (now or datetime.now(timezone.utc)).astimezone(timezone.utc)
        amz_date = ts.strftime("%Y%m%dT%H%M%SZ")
        date_stamp = ts.strftime("%Y%m%d")

        headers: dict[str, str] = {
            "host": self.netloc,
            "x-amz-content-sha256": payload_hash,
            "x-amz-date": amz_date,
        }
        if extra_headers:
            for k, v in extra_headers.items():
                headers[k.lower()] = v.strip()

        sorted_header_keys = sorted(headers.keys())
        canonical_headers = "".join(f"{k}:{headers[k]}\n" for k in sorted_header_keys)
        signed_headers = ";".join(sorted_header_keys)
        canonical_query = encode_query_string(query_params)

        canonical_request = "\n".join(
            [
                method.upper(),
                canonical_uri,
                canonical_query,
                canonical_headers,
                signed_headers,
                payload_hash,
            ]
        )
        credential_scope = f"{date_stamp}/{self.region}/s3/aws4_request"
        string_to_sign = "\n".join(
            [
                "AWS4-HMAC-SHA256",
                amz_date,
                credential_scope,
                hashlib.sha256(canonical_request.encode("utf-8")).hexdigest(),
            ]
        )
        sig_key = _signing_key(self.secret_key, date_stamp, self.region, "s3")
        signature = hmac.new(
            sig_key, string_to_sign.encode("utf-8"), hashlib.sha256
        ).hexdigest()

        out_headers: dict[str, str] = {
            "Host": self.netloc,
            "x-amz-date": amz_date,
            "x-amz-content-sha256": payload_hash,
            "Authorization": (
                f"AWS4-HMAC-SHA256 Credential={self.access_key}/{credential_scope}, "
                f"SignedHeaders={signed_headers}, Signature={signature}"
            ),
        }
        if extra_headers:
            for k, v in extra_headers.items():
                if k.lower() not in ("host", "x-amz-date", "x-amz-content-sha256", "authorization"):
                    out_headers[k] = v
        return out_headers

    def _request_uri(self, bucket: str, key: str = "") -> str:
        enc_bucket = urllib.parse.quote(bucket, safe="-_.~")
        if not key:
            return f"/{enc_bucket}"
        return f"/{enc_bucket}/{encode_s3_key(key.lstrip('/'))}"

    def _open_response(
        self,
        method: str,
        bucket: str,
        key: str = "",
        query_params: dict[str, str] | None = None,
        payload_hash: str = _EMPTY_SHA256,
        body: bytes | BinaryIO | None = None,
        content_length: int | None = None,
        extra_headers: dict[str, str] | None = None,
    ) -> tuple[http.client.HTTPConnection, http.client.HTTPResponse]:
        canonical_uri = self._request_uri(bucket, key)
        canonical_query = encode_query_string(query_params)
        target = f"{canonical_uri}?{canonical_query}" if canonical_query else canonical_uri

        hdrs = dict(extra_headers or {})
        if content_length is not None:
            hdrs["Content-Length"] = str(content_length)
        signed = self.sign_headers(
            method=method,
            canonical_uri=canonical_uri,
            query_params=query_params,
            payload_hash=payload_hash,
            extra_headers=hdrs,
        )

        conn = self._connect()
        try:
            conn.putrequest(method.upper(), target, skip_host=True, skip_accept_encoding=True)
            for k, v in signed.items():
                conn.putheader(k, v)
            conn.endheaders()
            if body is not None:
                if isinstance(body, (bytes, bytearray)):
                    conn.send(body)
                else:
                    while True:
                        chunk = body.read(_CHUNK_SIZE)
                        if not chunk:
                            break
                        conn.send(chunk)
            resp = conn.getresponse()
            return conn, resp
        except Exception:
            conn.close()
            raise

    def head_bucket(self, bucket: str) -> bool:
        conn, resp = self._open_response("HEAD", bucket)
        try:
            resp.read()
            if resp.status == 200:
                return True
            if resp.status in (404, 400):
                return False
            raise S3Error(resp.status, f"HEAD bucket '{bucket}' failed")
        finally:
            conn.close()

    def create_bucket_if_missing(self, bucket: str) -> bool:
        """Create bucket if it does not exist. Returns True if created."""
        if self.head_bucket(bucket):
            return False
        conn, resp = self._open_response("PUT", bucket)
        try:
            data = resp.read().decode("utf-8", errors="replace")
            if resp.status in (200, 204):
                return True
            if resp.status == 409 and (
                "BucketAlreadyOwnedByYou" in data or "BucketAlreadyExists" in data
            ):
                return False
            raise S3Error(resp.status, f"PUT bucket '{bucket}' failed", data)
        finally:
            conn.close()

    def list_objects(self, bucket: str, prefix: str = "") -> list[S3Object]:
        """List all objects in bucket using S3 ListObjectsV2 pagination."""
        results: list[S3Object] = []
        continuation_token: str | None = None
        while True:
            params: dict[str, str] = {"list-type": "2", "max-keys": "1000"}
            if prefix:
                params["prefix"] = prefix
            if continuation_token:
                params["continuation-token"] = continuation_token

            conn, resp = self._open_response("GET", bucket, query_params=params)
            try:
                raw = resp.read()
                if resp.status != 200:
                    raise S3Error(
                        resp.status,
                        f"list_objects '{bucket}' failed",
                        raw.decode("utf-8", errors="replace"),
                    )
            finally:
                conn.close()

            root = ET.fromstring(raw)
            for child in root:
                if _strip_ns(child.tag) != "Contents":
                    continue
                key = _child_text(child, "Key")
                if key is None:
                    continue
                size_txt = _child_text(child, "Size") or "0"
                etag = (_child_text(child, "ETag") or "").strip('"')
                last_mod = _child_text(child, "LastModified") or ""
                results.append(
                    S3Object(
                        key=key,
                        size=int(size_txt),
                        etag=etag,
                        last_modified=last_mod,
                    )
                )

            is_truncated = (_child_text(root, "IsTruncated") or "").lower() == "true"
            if not is_truncated:
                break
            next_token = _child_text(root, "NextContinuationToken")
            if not next_token:
                break
            continuation_token = next_token

        return results

    def get_object_bytes(self, bucket: str, key: str) -> bytes:
        conn, resp = self._open_response("GET", bucket, key=key)
        try:
            data = resp.read()
            if resp.status != 200:
                raise S3Error(
                    resp.status,
                    f"GET '{bucket}/{key}' failed",
                    data.decode("utf-8", errors="replace"),
                )
            return data
        finally:
            conn.close()

    def stream_object_to_file(
        self, bucket: str, key: str, dest_path: Path | str
    ) -> tuple[int, str]:
        """Stream an object directly to dest_path and return (size_bytes, sha256_hex)."""
        dest = Path(dest_path)
        dest.parent.mkdir(parents=True, exist_ok=True)
        digest = hashlib.sha256()
        total = 0
        conn, resp = self._open_response("GET", bucket, key=key)
        try:
            if resp.status != 200:
                body = resp.read().decode("utf-8", errors="replace")
                raise S3Error(resp.status, f"GET '{bucket}/{key}' failed", body)
            with open(dest, "wb") as fh:
                while True:
                    chunk = resp.read(_CHUNK_SIZE)
                    if not chunk:
                        break
                    fh.write(chunk)
                    digest.update(chunk)
                    total += len(chunk)
            return total, digest.hexdigest()
        finally:
            conn.close()

    def put_object_bytes(
        self,
        bucket: str,
        key: str,
        data: bytes,
        content_type: str = "application/octet-stream",
    ) -> None:
        payload_hash = hashlib.sha256(data).hexdigest()
        conn, resp = self._open_response(
            "PUT",
            bucket,
            key=key,
            payload_hash=payload_hash,
            body=data,
            content_length=len(data),
            extra_headers={"Content-Type": content_type},
        )
        try:
            resp_body = resp.read().decode("utf-8", errors="replace")
            if resp.status not in (200, 201, 204):
                raise S3Error(resp.status, f"PUT '{bucket}/{key}' failed", resp_body)
        finally:
            conn.close()

    def put_object_stream(
        self,
        bucket: str,
        key: str,
        fileobj: BinaryIO,
        size: int,
        sha256_hex: str,
        content_type: str = "application/octet-stream",
    ) -> None:
        conn, resp = self._open_response(
            "PUT",
            bucket,
            key=key,
            payload_hash=sha256_hex,
            body=fileobj,
            content_length=size,
            extra_headers={"Content-Type": content_type},
        )
        try:
            resp_body = resp.read().decode("utf-8", errors="replace")
            if resp.status not in (200, 201, 204):
                raise S3Error(resp.status, f"PUT '{bucket}/{key}' failed", resp_body)
        finally:
            conn.close()

    def delete_object(self, bucket: str, key: str) -> None:
        conn, resp = self._open_response("DELETE", bucket, key=key)
        try:
            resp_body = resp.read().decode("utf-8", errors="replace")
            if resp.status not in (200, 204, 404):
                raise S3Error(resp.status, f"DELETE '{bucket}/{key}' failed", resp_body)
        finally:
            conn.close()
