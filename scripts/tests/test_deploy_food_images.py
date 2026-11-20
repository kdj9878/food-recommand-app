import base64
import contextlib
import io
import json
import os
from pathlib import Path
import random
import runpy
import subprocess
import sys
import tempfile
import textwrap
import unittest
from unittest.mock import patch

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import deploy_food_images as deploy
import test_food_image_publication as fixtures
from test_upload_food_images import BUCKET, BASE_URL, metadata


class DeployImagesTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name).resolve()
        self.key = 'assets/images/foods/webp-v1/japchae.webp'
        self.entry = {'objectKey':self.key, 'sourcePath':self.key, 'dbImagePath':'/'+self.key,
                      'sha256':'b'*64, 'bytes':20, 'contentType':'image/webp',
                      'width':941, 'height':1672, 'inSeed':True}
        self.plan = {'entry':self.entry,'expectedPreviousSha256':'a'*64,'requestId':'release'}
        self.aws = fixtures.FakeReplacementAws(self.plan)

    def tearDown(self):
        self.temp.cleanup()

    def publish(self):
        return deploy.publish([self.entry], self.root, BUCKET, BASE_URL,
                              'DISTRIBUTION', 'release', self.root, self.aws)

    def test_versioned_replacement_and_retry_reuse(self):
        with patch.object(deploy.upload,'verify_delivery'):
            self.assertEqual(self.publish(),{'created':0,'replaced':1,'reused':0})
            self.assertEqual(self.publish(),{'created':0,'replaced':0,'reused':1})
        self.assertEqual(sum(c[1]=='put-object' for c in self.aws.calls),1)
        events=[json.loads(line)['event'] for line in (self.root/'japchae.jsonl').read_text().splitlines()]
        self.assertEqual(events,['prepared','written','verified'])

    def test_reuse_recovers_stale_cache_after_interrupted_deployment(self):
        self.aws.previous=metadata(self.entry)
        with patch.object(deploy.upload,'verify_delivery',side_effect=[deploy.upload.UploadError('stale'),None]):
            self.assertEqual(self.publish()['reused'],1)
        self.assertTrue(any(c[1]=='create-invalidation' for c in self.aws.calls))
        self.assertFalse(any(c[1]=='put-object' for c in self.aws.calls))

    def test_missing_object_is_created_and_access_errors_are_not_treated_as_missing(self):
        original=self.aws.call
        for code in ('404','NoSuchKey','NotFound','AccessDenied'):
            def missing(service,operation,*args):
                if operation=='head-object':raise deploy.upload.AwsError(operation,code)
                return original(service,operation,*args)
            with self.subTest(code=code),patch.object(self.aws,'call',side_effect=missing),patch.object(deploy.upload,'upload') as upload:
                if code=='AccessDenied':
                    with self.assertRaises(deploy.upload.AwsError):self.publish()
                    upload.assert_not_called()
                else:
                    self.assertEqual(self.publish()['created'],1)
                    upload.assert_called_once_with([self.entry],self.root,BUCKET,BASE_URL,self.aws)

    def test_target_metadata_versioning_and_checksum_failures_prevent_writes(self):
        for kind in ('domain','origin','versioning','checksum','invalid-checksum','distribution'):
            self.aws=fixtures.FakeReplacementAws(self.plan)
            if kind=='domain':self.aws.domain='wrong.cloudfront.net'
            if kind=='origin':self.aws.origin='wrong.s3.ap-northeast-2.amazonaws.com'
            if kind=='versioning':self.aws.versioning='Suspended'
            if kind=='checksum':self.aws.previous['ChecksumSHA256']=base64.b64encode(b'short').decode()
            if kind=='invalid-checksum':self.aws.previous['ChecksumSHA256']='!'
            with self.subTest(kind=kind),self.assertRaises(ValueError):
                if kind=='distribution':
                    deploy.publish([self.entry],self.root,BUCKET,BASE_URL,'invalid-id','release',self.root,self.aws)
                else:self.publish()
            self.assertFalse(any(c[1]=='put-object' for c in self.aws.calls))

    def test_identical_checksum_with_wrong_metadata_is_rejected(self):
        self.aws.previous=metadata(self.entry)
        self.aws.previous['ContentType']='image/png'
        with self.assertRaises(deploy.upload.UploadError):self.publish()

    def create_seed(self):
        seed=self.root/'seed/cuisines'
        seed.mkdir(parents=True)
        (seed/'kr.json').write_text(json.dumps({'cuisineType':'KR','foods':[{
            'name':'잡채','englishName':'japchae','category':'NOODLE',
            'shortDescription':'당면','description':'채소와 당면'}]}))
        source=self.root/'assets/images/foods/japchae.png'
        source.parent.mkdir(parents=True)
        return source

    def test_build_validates_source_and_produces_decodable_webp_without_touching_png(self):
        source=self.create_seed()
        Image.frombytes('RGB',(941,1672),random.Random(1).randbytes(941*1672*3)).save(source)
        original=source.read_bytes()
        output=self.root/'output'
        entries=deploy.build(self.root,output)
        self.assertEqual(len(entries),1)
        self.assertEqual(source.read_bytes(),original)
        with Image.open(output/'webp'/entries[0]['sourcePath']) as image:
            self.assertEqual(image.format,'WEBP')
            self.assertEqual(image.size,(941,1672))
        self.assertEqual(entries[0]['sourcePngSha256'],deploy.upload.digest(source))
        with self.assertRaises(FileExistsError):deploy.build(self.root,output)

    def test_build_rejects_missing_or_invalid_source_before_aws(self):
        source=self.create_seed()
        with self.assertRaises(OSError):deploy.build(self.root,self.root/'output')
        source.write_bytes(b'bad png')
        with self.assertRaises(ValueError):deploy.build(self.root,self.root/'output')

    def commit(self, message='change'):
        deploy.git(self.root,'add','.')
        deploy.git(self.root,'-c','user.name=Test','-c','user.email=test@example.invalid',
                   'commit','-m',message)
        return deploy.git(self.root,'rev-parse','HEAD').strip()

    def history(self, publisher=True):
        source=self.create_seed()
        source.write_bytes(b'original')
        if publisher:
            scripts=self.root/'scripts'
            scripts.mkdir()
            (scripts/'deploy_food_images.py').write_text('# publisher')
        deploy.git(self.root,'init','-b','main')
        return source,self.commit('successful deployment')

    def test_selects_new_and_changed_images_across_multiple_commits(self):
        source,baseline=self.history()
        source.write_bytes(b'changed approved image')
        self.commit('image changed')
        seed=self.root/'seed/cuisines/kr.json'
        document=json.loads(seed.read_text())
        new=dict(document['foods'][0],name='새 음식',englishName='new-food')
        document['foods'].append(new)
        seed.write_text(json.dumps(document))
        (source.parent/'new-food.png').write_bytes(b'new image')
        (source.parent/'unused.png').write_bytes(b'orphan not in seed')
        self.commit('new food')
        (self.root/'README.md').write_text('unrelated change')
        self.commit('latest commit without image changes')
        self.assertEqual([f.english_name for f in deploy.select_foods(self.root,baseline)],['japchae','new-food'])
        # 실패 재시도에서도 마지막 성공 기준을 유지하면 같은 두 이미지를 다시 선택
        self.assertEqual(len(deploy.select_foods(self.root,baseline)),2)

    def test_new_seed_references_preexisting_png_and_removed_food_is_not_published(self):
        source,baseline=self.history()
        (source.parent/'previously-unused.png').write_bytes(b'already tracked PNG')
        baseline=self.commit()
        seed=self.root/'seed/cuisines/kr.json'
        document=json.loads(seed.read_text())
        document['foods']=[dict(document['foods'][0],englishName='previously-unused')]
        seed.write_text(json.dumps(document))
        self.commit()
        self.assertEqual([f.english_name for f in deploy.select_foods(self.root,baseline)],['previously-unused'])

    def test_no_image_change_skips_conversion_and_aws(self):
        source,baseline=self.history()
        document=json.loads((self.root/'seed/cuisines/kr.json').read_text())
        document['foods'][0]['description']='설명만 수정'
        (self.root/'seed/cuisines/kr.json').write_text(json.dumps(document))
        self.commit()
        output=self.root/'output'
        with patch.object(deploy.optimizer,'optimize') as optimize:
            self.assertEqual(deploy.build(self.root,output,baseline),[])
            optimize.assert_not_called()
        self.assertEqual(json.loads((output/'png-manifest.json').read_text()),[])
        self.assertFalse((output/'webp').exists())
        args=['--root',str(self.root),'--output',str(self.root/'cli-output'),
              '--bucket','','--base-url','','--distribution-id','','--release','release','--since',baseline]
        with patch.object(deploy.upload,'AwsCli') as aws,patch.object(deploy,'publish') as publish,contextlib.redirect_stdout(io.StringIO()) as stdout:
            self.assertEqual(deploy.main(args),0)
            self.assertTrue(json.loads(stdout.getvalue())['skipped'])
            aws.assert_not_called()
            publish.assert_not_called()

    def test_encoder_or_dependency_change_requests_full_publication(self):
        source,baseline=self.history()
        for filename in ['optimize_food_images.py','requirements-images.txt']:
            (self.root/'scripts'/filename).write_text('encoder version changed')
            self.commit()
            self.assertEqual([f.english_name for f in deploy.select_foods(self.root,baseline)],['japchae'])
            baseline=deploy.git(self.root,'rev-parse','HEAD').strip()
        # 현재 시드에 남은 음식의 이미지 삭제는 검증에서 중단
        source.unlink()
        self.commit()
        with self.assertRaises(OSError):deploy.build(self.root,self.root/'deleted-output',baseline)

    def test_first_rollout_uses_full_selection_and_invalid_baseline_fails(self):
        source,baseline=self.history(publisher=False)
        self.assertEqual(len(deploy.select_foods(self.root)),1)
        self.assertEqual(len(deploy.select_foods(self.root,baseline)),1)
        with self.assertRaises(ValueError):deploy.select_foods(self.root,'--all')
        with self.assertRaises(subprocess.CalledProcessError):deploy.select_foods(self.root,'0'*40)
        deploy.git(self.root,'checkout','--orphan','different-history')
        self.commit('unrelated history')
        with self.assertRaises(subprocess.CalledProcessError):deploy.select_foods(self.root,baseline)

    def test_full_flag_overrides_incremental_baseline(self):
        self.history()
        args=['--root',str(self.root),'--output',str(self.root/'output'),
              '--bucket',BUCKET,'--base-url',BASE_URL,'--distribution-id','DISTRIBUTION',
              '--release','release','--since','invalid-ignored-for-full','--full']
        with patch.object(deploy,'build',return_value=[self.entry]) as build,patch.object(deploy,'publish',return_value={}),contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(deploy.main(args),0)
            build.assert_called_once_with(self.root,self.root/'output',None)

    def test_workflow_baseline_lookup_preserves_api_failure_instead_of_full_fallback(self):
        root=Path(deploy.__file__).resolve().parents[1]
        workflow=(root/'.github/workflows/server-deploy.yml').read_text()
        step=workflow.split('      - name: Find last successful server deployment\n',1)[1]
        script=step.split('        run: |\n',1)[1].split('      - name:',1)[0]
        script=textwrap.dedent(script)
        executable=self.root/'gh'
        executable.write_text('#!/bin/sh\nprintf "%s" "$FAKE_SHA"\nexit "$FAKE_STATUS"\n')
        executable.chmod(0o755)
        for name,sha,status in [('success','a'*40,'0'),('first','','0'),('error','','1')]:
            destination=self.root/(name+'-environment.txt')
            env=dict(os.environ,PATH=str(self.root)+os.pathsep+os.environ['PATH'],
                     GITHUB_REPOSITORY='example/food',GITHUB_ENV=str(destination),
                     FAKE_SHA=sha,FAKE_STATUS=status)
            result=subprocess.run(['bash','-e','-c',script],env=env,capture_output=True,text=True)
            with self.subTest(name=name):
                if status=='0':
                    self.assertEqual(result.returncode,0,result.stderr)
                    self.assertEqual(destination.read_text(),'FOOD_IMAGES_BASELINE='+sha+'\n')
                else:
                    self.assertNotEqual(result.returncode,0)
                    self.assertFalse(destination.exists())

    def test_main_success_and_failure_exit_codes(self):
        args=['--root',str(self.root),'--output',str(self.root/'output'),
              '--bucket',BUCKET,'--base-url',BASE_URL,'--distribution-id','DISTRIBUTION','--release','release']
        with patch.object(deploy,'build',return_value=[self.entry]),patch.object(deploy,'publish',return_value={'created':1}) as publish,contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(deploy.main(args),0)
            publish.assert_called_once()
        with patch.object(deploy,'build',side_effect=ValueError('invalid')),contextlib.redirect_stderr(io.StringIO()):
            self.assertEqual(deploy.main(args),1)
        with patch.object(sys,'argv',['deploy_food_images.py',*args]),patch('deploy_food_images.build',side_effect=ValueError('invalid')),contextlib.redirect_stderr(io.StringIO()):
            # __main__ 별도 로딩의 인자 파싱과 실패 종료
            with self.assertRaises(SystemExit) as exited:
                runpy.run_path(deploy.__file__,run_name='__main__')
            self.assertEqual(exited.exception.code,1)

    def test_configuration_errors_name_variables_without_exposing_values(self):
        with self.assertRaisesRegex(deploy.ConfigurationError,'FOOD_IMAGES_S3_BUCKET.*FOOD_IMAGES_BASE_URL.*FOOD_IMAGES_DISTRIBUTION_ID'):
            deploy.validate_configuration('',' ','')
        for values,variable in [
            (('private-value-must-not-appear',BASE_URL,'DISTRIBUTION'),'FOOD_IMAGES_S3_BUCKET'),
            ((BUCKET,'https://private-value-must-not-appear.example.com','DISTRIBUTION'),'FOOD_IMAGES_BASE_URL'),
            ((BUCKET,BASE_URL,'private-value-must-not-appear'),'FOOD_IMAGES_DISTRIBUTION_ID')]:
            with self.subTest(variable=variable),self.assertRaises(deploy.ConfigurationError) as raised:
                deploy.validate_configuration(*values)
            self.assertIn(variable,str(raised.exception))
            self.assertNotIn('private-value-must-not-appear',str(raised.exception))

    def test_main_missing_configuration_and_aws_access_denied_have_actionable_safe_errors(self):
        args=['--root',str(self.root),'--output',str(self.root/'output'),
              '--bucket',BUCKET,'--base-url',BASE_URL,'--distribution-id','DISTRIBUTION','--release','release']
        missing=list(args)
        missing[missing.index('--bucket')+1]=''
        with patch.object(deploy,'build',return_value=[self.entry]),patch.object(deploy,'publish') as publish,contextlib.redirect_stderr(io.StringIO()) as stderr:
            self.assertEqual(deploy.main(missing),1)
            self.assertIn('production 필수 변수 누락: FOOD_IMAGES_S3_BUCKET',stderr.getvalue())
            publish.assert_not_called()
        with patch.object(deploy,'build',return_value=[self.entry]),patch.object(deploy,'publish',side_effect=deploy.upload.AwsError('get-distribution','AccessDenied')),contextlib.redirect_stderr(io.StringIO()) as stderr:
            self.assertEqual(deploy.main(args),1)
            self.assertIn('AWS get-distribution 실패 (AccessDenied)',stderr.getvalue())
        with patch.object(deploy,'build',return_value=[self.entry]),patch.object(deploy,'publish',side_effect=ValueError('private-value-must-not-appear')),contextlib.redirect_stderr(io.StringIO()) as stderr:
            self.assertEqual(deploy.main(args),1)
            self.assertIn('단계=S3·CloudFront 게시·검증',stderr.getvalue())
            self.assertNotIn('private-value-must-not-appear',stderr.getvalue())

    def test_deployment_contract_excludes_assets_and_gates_ec2_on_publication(self):
        root=Path(deploy.__file__).resolve().parents[1]
        self.assertNotIn('COPY --chown=app:app assets', (root/'Dockerfile.backend').read_text())
        self.assertIn('assets',(root/'.dockerignore').read_text().splitlines())
        workflow=(root/'.github/workflows/server-deploy.yml').read_text()
        self.assertIn('needs: [build-images, publish-food-images]',workflow)
        self.assertIn('python3 scripts/deploy_food_images.py',workflow)
        self.assertIn('runs?status=success&branch=main&per_page=1',workflow)
        self.assertIn('fetch-depth: 0',workflow)
        self.assertIn('--since "${FOOD_IMAGES_BASELINE:-}"',workflow)
        self.assertIn('full_food_images:',workflow)


if __name__=='__main__':
    unittest.main()
