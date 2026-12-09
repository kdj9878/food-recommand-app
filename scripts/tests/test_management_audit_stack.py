"""관리 API 감사의 수집·보관·전송 권한 계약 검증."""

import json
from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]


class ManagementAuditStackTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.template = json.loads((ROOT / 'deploy/management-audit-stack.json').read_text())
        cls.resources = cls.template['Resources']

    def test_management_reads_and_writes_across_regions_without_paid_event_types(self):
        trail = self.resources['ManagementTrail']['Properties']
        self.assertTrue(trail['IsLogging'])
        self.assertTrue(trail['IsMultiRegionTrail'])
        self.assertTrue(trail['IncludeGlobalServiceEvents'])
        self.assertFalse(trail['IsOrganizationTrail'])
        self.assertTrue(trail['EnableLogFileValidation'])
        self.assertEqual([{'IncludeManagementEvents': True, 'ReadWriteType': 'All'}], trail['EventSelectors'])
        for field in ('InsightSelectors', 'AdvancedEventSelectors', 'CloudWatchLogsRoleArn', 'KMSKeyId'):
            self.assertNotIn(field, trail)

    def test_private_encrypted_seoul_storage_expires_and_survives_stack_removal(self):
        bucket = self.resources['AuditBucket']['Properties']
        self.assertTrue(all(bucket['PublicAccessBlockConfiguration'].values()))
        self.assertEqual([{'ObjectOwnership': 'BucketOwnerEnforced'}], bucket['OwnershipControls']['Rules'])
        encryption, = bucket['BucketEncryption']['ServerSideEncryptionConfiguration']
        self.assertEqual('AES256', encryption['ServerSideEncryptionByDefault']['SSEAlgorithm'])
        rule, = bucket['LifecycleConfiguration']['Rules']
        self.assertEqual('Enabled', rule['Status'])
        self.assertEqual({'Ref': 'RetentionDays'}, rule['ExpirationInDays'])
        self.assertEqual({'Type': 'Number', 'Default': 400, 'AllowedValues': [400, 731]},
                         self.template['Parameters']['RetentionDays'])
        assertion, = self.template['Rules']['SeoulStorage']['Assertions']
        self.assertEqual([{'Ref': 'AWS::Region'}, 'ap-northeast-2'], assertion['Assert']['Fn::Equals'])
        for resource in self.resources.values():
            self.assertEqual('Retain', resource['DeletionPolicy'])
            self.assertEqual('Retain', resource['UpdateReplacePolicy'])
        self.assertEqual({'AWS::S3::Bucket', 'AWS::S3::BucketPolicy', 'AWS::CloudTrail::Trail'},
                         {resource['Type'] for resource in self.resources.values()})

    def test_delivery_is_bound_to_its_trail_account_prefix_and_tls(self):
        trail = self.resources['ManagementTrail']
        policy = self.resources['AuditBucketPolicy']['Properties']
        self.assertEqual('AuditBucketPolicy', trail['DependsOn'])
        self.assertEqual(trail['Properties']['S3BucketName'], policy['Bucket'])
        statements = policy['PolicyDocument']['Statement']
        allow = [s for s in statements if s['Effect'] == 'Allow']
        self.assertEqual(2, len(allow))
        self.assertEqual({'s3:GetBucketAcl', 's3:PutObject'}, {s['Action'] for s in allow})
        for statement in allow:
            self.assertEqual({'Service': 'cloudtrail.amazonaws.com'}, statement['Principal'])
            source = statement['Condition']['StringEquals']['aws:SourceArn']['Fn::Sub']
            self.assertEqual('arn:${AWS::Partition}:cloudtrail:${AWS::Region}:${AWS::AccountId}:trail/'
                             + trail['Properties']['TrailName'], source)
        write, = [s for s in allow if s['Action'] == 's3:PutObject']
        self.assertEqual('${AuditBucket.Arn}/AWSLogs/${AWS::AccountId}/*', write['Resource']['Fn::Sub'])
        self.assertEqual('bucket-owner-full-control', write['Condition']['StringEquals']['s3:x-amz-acl'])
        deny, = [s for s in statements if s['Effect'] == 'Deny']
        self.assertEqual(('*', 's3:*'), (deny['Principal'], deny['Action']))
        self.assertEqual({'Bool': {'aws:SecureTransport': 'false'}}, deny['Condition'])
        self.assertEqual([{'Fn::GetAtt': ['AuditBucket', 'Arn']}, {'Fn::Sub': '${AuditBucket.Arn}/*'}],
                         deny['Resource'])


if __name__ == '__main__':
    unittest.main()
